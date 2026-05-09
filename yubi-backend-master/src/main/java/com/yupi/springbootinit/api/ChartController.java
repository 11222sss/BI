package com.yupi.springbootinit.api;

import cn.hutool.core.io.FileUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yupi.springbootinit.annotation.AuthCheck;
import com.yupi.springbootinit.mq.bi.BiMessageProducer;
import com.yupi.springbootinit.common.BaseResponse;
import com.yupi.springbootinit.common.DeleteRequest;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.common.ResultUtils;
import com.yupi.springbootinit.constant.CommonConstant;
import com.yupi.springbootinit.constant.UserConstant;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.exception.ThrowUtils;
import com.yupi.springbootinit.manager.RedisLimiterManager;
import com.yupi.springbootinit.integration.client.AiManager;
import com.yupi.springbootinit.model.dto.chart.*;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.entity.bi.DataAnalysisResultDO;
import com.yupi.springbootinit.model.entity.bi.DataExcelFileDO;
import com.yupi.springbootinit.model.vo.BiResponse;
import com.yupi.springbootinit.model.vo.ChartMqTaskStatusVO;
import com.yupi.springbootinit.model.vo.ChartRecordVO;
import com.yupi.springbootinit.service.UserService;
import com.yupi.springbootinit.service.bi.DataAnalysisResultService;
import com.yupi.springbootinit.service.bi.DataExcelFileService;
import com.yupi.springbootinit.service.bi.DataExcelRowService;
import com.yupi.springbootinit.service.chart.ChartMqResultRedisService;
import com.yupi.springbootinit.service.chart.ChartTaskBloomFilterService;
import com.yupi.springbootinit.service.chartresult.ChartResultStorageService;
import com.yupi.springbootinit.utils.ExcelUtils;
import com.yupi.springbootinit.utils.SqlUtils;
import com.yupi.springbootinit.utils.bi.BiChartMetricsJson;
import com.yupi.springbootinit.utils.bi.BiChartRecordAdapter;
import com.yupi.springbootinit.utils.bi.ChartAiOutputParser;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.stream.Collectors;

/**
 * 智能图表（数据落库：data_excel_file + data_analysis_result）
 */
@RestController
@RequestMapping("/chart")
@Slf4j
public class ChartController {

    @Resource
    private DataExcelFileService dataExcelFileService;

    @Resource
    private DataExcelRowService dataExcelRowService;

    @Resource
    private DataAnalysisResultService dataAnalysisResultService;

    @Resource
    private UserService userService;

    @Resource
    private AiManager aiManager;

    @Resource
    private RedisLimiterManager redisLimiterManager;

    @Resource
    private ThreadPoolExecutor threadPoolExecutor;

    @Resource
    private BiMessageProducer biMessageProducer;

    @Resource
    private ChartResultStorageService chartResultStorageService;

    @Resource
    private ChartMqResultRedisService chartMqResultRedisService;

    @Resource
    private ChartTaskBloomFilterService chartTaskBloomFilterService;

    @PostMapping("/add")
    public BaseResponse<Long> addChart(@RequestBody ChartAddRequest chartAddRequest, HttpServletRequest request) {
        if (chartAddRequest == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        User loginUser = userService.getLoginUser(request);
        DataExcelFileDO file = new DataExcelFileDO();
        file.setUserId(loginUser.getId());
        file.setFilename(StringUtils.defaultIfBlank(chartAddRequest.getName(), "未命名图表"));
        file.setFileSuffix("xlsx");
        file.setFileSize(0);
        file.setConversationId(0L);
        file.setStatus(1);
        boolean result = dataExcelFileService.save(file);
        ThrowUtils.throwIf(!result, ErrorCode.OPERATION_ERROR);
        DataAnalysisResultDO ar = new DataAnalysisResultDO();
        ar.setFileId(file.getId());
        ar.setUserId(loginUser.getId());
        ar.setConversationId(0L);
        ar.setMetrics(BiChartMetricsJson.buildWithPipeline(chartAddRequest.getGoal(), chartAddRequest.getChartType(),
                null, null, "wait"));
        ar.setStatus(1);
        dataAnalysisResultService.save(ar);
        return ResultUtils.success(file.getId());
    }

    @PostMapping("/delete")
    public BaseResponse<Boolean> deleteChart(@RequestBody DeleteRequest deleteRequest, HttpServletRequest request) {
        if (deleteRequest == null || deleteRequest.getId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        User user = userService.getLoginUser(request);
        long id = deleteRequest.getId();
        DataExcelFileDO oldFile = dataExcelFileService.getById(id);
        if (oldFile == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR);
        }
        if (!oldFile.getUserId().equals(user.getId()) && !userService.isAdmin(request)) {
            throw new BusinessException(ErrorCode.NO_AUTH_ERROR);
        }
        boolean b = dataExcelFileService.removeById(id);
        dataExcelRowService.removeByFileId(id);
        DataAnalysisResultDO ar = dataAnalysisResultService.getByFileId(id);
        if (ar != null) {
            dataAnalysisResultService.removeById(ar.getId());
        }
        return ResultUtils.success(b);
    }

    @PostMapping("/update")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> updateChart(@RequestBody ChartUpdateRequest chartUpdateRequest) {
        if (chartUpdateRequest == null || chartUpdateRequest.getId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        long id = chartUpdateRequest.getId();
        DataExcelFileDO oldFile = dataExcelFileService.getById(id);
        if (oldFile == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR);
        }
        if (StringUtils.isNotBlank(chartUpdateRequest.getName())) {
            oldFile.setFilename(chartUpdateRequest.getName());
        }
        dataExcelFileService.updateById(oldFile);
        DataAnalysisResultDO ar = dataAnalysisResultService.getByFileId(id);
        if (ar != null) {
            if (chartUpdateRequest.getGoal() != null || chartUpdateRequest.getChartType() != null) {
                ar.setMetrics(BiChartMetricsJson.mergeGoalAndChartType(ar.getMetrics(),
                        chartUpdateRequest.getGoal(), chartUpdateRequest.getChartType()));
            }
            if (chartUpdateRequest.getGenChart() != null) {
                ar.setChartConfig(chartUpdateRequest.getGenChart());
            }
            if (chartUpdateRequest.getGenResult() != null) {
                ar.setAnalysis(chartUpdateRequest.getGenResult());
            }
            dataAnalysisResultService.updateById(ar);
        }
        return ResultUtils.success(true);
    }

    @GetMapping("/get")
    public BaseResponse<ChartRecordVO> getChartById(long id, HttpServletRequest request) {
        if (id <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        ChartRecordVO vo = loadVo(id);
        if (vo == null || vo.getId() == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR);
        }
        return ResultUtils.success(vo);
    }

    @PostMapping("/list/page")
    public BaseResponse<Page<ChartRecordVO>> listChartByPage(@RequestBody ChartQueryRequest chartQueryRequest,
            HttpServletRequest request) {
        long current = chartQueryRequest.getCurrent();
        long size = chartQueryRequest.getPageSize();
        ThrowUtils.throwIf(size > 20, ErrorCode.PARAMS_ERROR);
        Page<DataExcelFileDO> filePage = dataExcelFileService.page(new Page<>(current, size),
                buildFileQuery(chartQueryRequest));
        return ResultUtils.success(toVoPage(filePage));
    }

    @PostMapping("/my/list/page")
    public BaseResponse<Page<ChartRecordVO>> listMyChartByPage(@RequestBody ChartQueryRequest chartQueryRequest,
            HttpServletRequest request) {
        if (chartQueryRequest == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        User loginUser = userService.getLoginUser(request);
        chartQueryRequest.setUserId(loginUser.getId());
        long current = chartQueryRequest.getCurrent();
        long size = chartQueryRequest.getPageSize();
        ThrowUtils.throwIf(size > 20, ErrorCode.PARAMS_ERROR);
        Page<DataExcelFileDO> filePage = dataExcelFileService.page(new Page<>(current, size),
                buildFileQuery(chartQueryRequest));
        return ResultUtils.success(toVoPage(filePage));
    }

    @PostMapping("/edit")
    public BaseResponse<Boolean> editChart(@RequestBody ChartEditRequest chartEditRequest, HttpServletRequest request) {
        if (chartEditRequest == null || chartEditRequest.getId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        User loginUser = userService.getLoginUser(request);
        long id = chartEditRequest.getId();
        DataExcelFileDO oldFile = dataExcelFileService.getById(id);
        if (oldFile == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR);
        }
        if (!oldFile.getUserId().equals(loginUser.getId()) && !userService.isAdmin(loginUser)) {
            throw new BusinessException(ErrorCode.NO_AUTH_ERROR);
        }
        if (StringUtils.isNotBlank(chartEditRequest.getName())) {
            oldFile.setFilename(chartEditRequest.getName());
        }
        dataExcelFileService.updateById(oldFile);
        DataAnalysisResultDO ar = dataAnalysisResultService.getByFileId(id);
        if (ar != null && (chartEditRequest.getGoal() != null || chartEditRequest.getChartType() != null)) {
            ar.setMetrics(BiChartMetricsJson.mergeGoalAndChartType(ar.getMetrics(),
                    chartEditRequest.getGoal(), chartEditRequest.getChartType()));
            dataAnalysisResultService.updateById(ar);
        }
        return ResultUtils.success(true);
    }

    @PostMapping("/gen")
    public BaseResponse<BiResponse> genChartByAi(@RequestPart("file") MultipartFile multipartFile,
            GenChartByAiRequest genChartByAiRequest, HttpServletRequest request) {
        String name = genChartByAiRequest.getName();
        String goal = genChartByAiRequest.getGoal();
        String chartType = genChartByAiRequest.getChartType();
        ThrowUtils.throwIf(StringUtils.isBlank(goal), ErrorCode.PARAMS_ERROR, "目标为空");
        ThrowUtils.throwIf(StringUtils.isNotBlank(name) && name.length() > 100, ErrorCode.PARAMS_ERROR, "名称过长");
        long size = multipartFile.getSize();
        String originalFilename = multipartFile.getOriginalFilename();
        final long ONE_MB = 1024 * 1024L;
        ThrowUtils.throwIf(size > ONE_MB, ErrorCode.PARAMS_ERROR, "文件超过 1M");
        String suffix = FileUtil.getSuffix(originalFilename);
        final List<String> validFileSuffixList = Arrays.asList("xlsx");
        ThrowUtils.throwIf(!validFileSuffixList.contains(suffix), ErrorCode.PARAMS_ERROR, "文件后缀非法");

        User loginUser = userService.getLoginUser(request);
        redisLimiterManager.doRateLimit("genChartByAi_" + loginUser.getId());
        long biModelId = CommonConstant.BI_MODEL_ID;

        StringBuilder userInput = new StringBuilder();
        userInput.append("分析需求：").append("\n");
        String userGoal = goal;
        if (StringUtils.isNotBlank(chartType)) {
            userGoal += "，请使用" + chartType;
        }
        userInput.append(userGoal).append("\n");
        userInput.append("原始数据：").append("\n");
        String csvData = ExcelUtils.excelToCsv(multipartFile);
        userInput.append(csvData).append("\n");

        DataExcelFileDO file = new DataExcelFileDO();
        file.setUserId(loginUser.getId());
        file.setFilename(StringUtils.defaultIfBlank(name, originalFilename));
        file.setFileSuffix(suffix);
        file.setFileSize((int) Math.min(size, Integer.MAX_VALUE));
        file.setConversationId(0L);
        file.setStatus(1);
        boolean saved = dataExcelFileService.save(file);
        ThrowUtils.throwIf(!saved, ErrorCode.SYSTEM_ERROR, "图表保存失败");
        dataExcelRowService.saveRowsFromUpload(file.getId(), loginUser.getId(), multipartFile);
        DataAnalysisResultDO ar = new DataAnalysisResultDO();
        ar.setFileId(file.getId());
        ar.setUserId(loginUser.getId());
        ar.setConversationId(0L);
        ar.setMetrics(BiChartMetricsJson.buildWithPipeline(goal, chartType, null, null, "running"));
        ar.setStatus(1);
        dataAnalysisResultService.save(ar);

        String result = aiManager.doChat(biModelId, userInput.toString());
        ChartAiOutputParser.Parsed parsed = ChartAiOutputParser.parse(result);
        if (StringUtils.isBlank(parsed.getGenChart()) || StringUtils.isBlank(parsed.getGenResult())) {
            handleChartUpdateError(file.getId(), "AI 生成错误：图表或结论为空");
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "AI 生成错误");
        }
        String genChart = parsed.getGenChart();
        String genResult = parsed.getGenResult();

        ar.setChartConfig(genChart);
        ar.setAnalysis(genResult);
        ar.setSummary(StringUtils.trimToNull(parsed.getSummary()));
        ar.setSuggestions(StringUtils.trimToNull(parsed.getSuggestions()));
        ar.setStatus(2);
        ar.setMetrics(BiChartMetricsJson.mergePipeline(ar.getMetrics(), "succeed"));
        dataAnalysisResultService.updateById(ar);
        DataExcelFileDO uf = new DataExcelFileDO();
        uf.setId(file.getId());
        uf.setStatus(2);
        dataExcelFileService.updateById(uf);
        chartResultStorageService.storeChartResult(file.getId(), loginUser.getId(), genChart);

        BiResponse biResponse = new BiResponse();
        biResponse.setGenChart(genChart);
        biResponse.setGenResult(genResult);
        biResponse.setChartId(file.getId());
        return ResultUtils.success(biResponse);
    }

    @PostMapping("/gen/async")
    public BaseResponse<BiResponse> genChartByAiAsync(@RequestPart("file") MultipartFile multipartFile,
            GenChartByAiRequest genChartByAiRequest, HttpServletRequest request) {
        String name = genChartByAiRequest.getName();
        String goal = genChartByAiRequest.getGoal();
        String chartType = genChartByAiRequest.getChartType();
        ThrowUtils.throwIf(StringUtils.isBlank(goal), ErrorCode.PARAMS_ERROR, "目标为空");
        ThrowUtils.throwIf(StringUtils.isNotBlank(name) && name.length() > 100, ErrorCode.PARAMS_ERROR, "名称过长");
        long size = multipartFile.getSize();
        String originalFilename = multipartFile.getOriginalFilename();
        final long ONE_MB = 1024 * 1024L;
        ThrowUtils.throwIf(size > ONE_MB, ErrorCode.PARAMS_ERROR, "文件超过 1M");
        String suffix = FileUtil.getSuffix(originalFilename);
        final List<String> validFileSuffixList = Arrays.asList("xlsx", "xls");
        ThrowUtils.throwIf(!validFileSuffixList.contains(suffix), ErrorCode.PARAMS_ERROR, "文件后缀非法");

        User loginUser = userService.getLoginUser(request);
        redisLimiterManager.doRateLimit("genChartByAi_" + loginUser.getId());
        long biModelId = CommonConstant.BI_MODEL_ID;

        StringBuilder userInput = new StringBuilder();
        userInput.append("分析需求：").append("\n");
        String userGoal = goal;
        if (StringUtils.isNotBlank(chartType)) {
            userGoal += "，请使用" + chartType;
        }
        userInput.append(userGoal).append("\n");
        userInput.append("原始数据：").append("\n");
        String csvData = ExcelUtils.excelToCsv(multipartFile);
        userInput.append(csvData).append("\n");

        DataExcelFileDO file = new DataExcelFileDO();
        file.setUserId(loginUser.getId());
        file.setFilename(StringUtils.defaultIfBlank(name, originalFilename));
        file.setFileSuffix(suffix);
        file.setFileSize((int) Math.min(size, Integer.MAX_VALUE));
        file.setConversationId(0L);
        file.setStatus(1);
        boolean saveResult = dataExcelFileService.save(file);
        ThrowUtils.throwIf(!saveResult, ErrorCode.SYSTEM_ERROR, "图表保存失败");
        dataExcelRowService.saveRowsFromUpload(file.getId(), loginUser.getId(), multipartFile);
        DataAnalysisResultDO ar = new DataAnalysisResultDO();
        ar.setFileId(file.getId());
        ar.setUserId(loginUser.getId());
        ar.setConversationId(0L);
        ar.setMetrics(BiChartMetricsJson.buildWithPipeline(goal, chartType, null, null, "wait"));
        ar.setStatus(1);
        dataAnalysisResultService.save(ar);

        final long savedFileId = file.getId();
        final long userId = loginUser.getId();
        CompletableFuture.runAsync(() -> {
            long taskStart = System.currentTimeMillis();
            log.info("[chart/async] 后台任务开始 fileId={} userId={}", savedFileId, userId);
            try {
                DataAnalysisResultDO row = dataAnalysisResultService.getByFileId(savedFileId);
                if (row == null) {
                    handleChartUpdateError(savedFileId, "分析记录不存在");
                    return;
                }
                row.setMetrics(BiChartMetricsJson.mergePipeline(row.getMetrics(), "running"));
                boolean b = dataAnalysisResultService.updateById(row);
                if (!b) {
                    handleChartUpdateError(savedFileId, "更新执行中状态失败");
                    return;
                }
                log.info("[chart/async] 状态=running，即将调用大模型 fileId={}", savedFileId);
                String result = aiManager.doChat(biModelId, userInput.toString());
                ChartAiOutputParser.Parsed parsed = ChartAiOutputParser.parse(result);
                if (StringUtils.isBlank(parsed.getGenChart()) || StringUtils.isBlank(parsed.getGenResult())) {
                    log.warn("[chart/async] AI 返回图表或结论为空 fileId={}", savedFileId);
                    handleChartUpdateError(savedFileId, "AI 生成错误：图表或结论为空");
                    return;
                }
                String genChart = parsed.getGenChart();
                String genResult = parsed.getGenResult();
                DataAnalysisResultDO upd = dataAnalysisResultService.getByFileId(savedFileId);
                upd.setChartConfig(genChart);
                upd.setAnalysis(genResult);
                upd.setSummary(StringUtils.trimToNull(parsed.getSummary()));
                upd.setSuggestions(StringUtils.trimToNull(parsed.getSuggestions()));
                upd.setStatus(2);
                upd.setMetrics(BiChartMetricsJson.mergePipeline(upd.getMetrics(), "succeed"));
                boolean updateResult = dataAnalysisResultService.updateById(upd);
                if (!updateResult) {
                    handleChartUpdateError(savedFileId, "更新成功状态失败");
                    return;
                }
                DataExcelFileDO fUp = new DataExcelFileDO();
                fUp.setId(savedFileId);
                fUp.setStatus(2);
                dataExcelFileService.updateById(fUp);
                chartResultStorageService.storeChartResult(savedFileId, userId, genChart);
                log.info("[chart/async] 任务完成 fileId={} 总耗时Ms={}", savedFileId, System.currentTimeMillis() - taskStart);
            } catch (Exception e) {
                log.error("[chart/async] 任务异常 fileId={}", savedFileId, e);
                handleChartUpdateError(savedFileId, StringUtils.defaultIfBlank(e.getMessage(), "未知异常"));
            }
        }, threadPoolExecutor);

        BiResponse biResponse = new BiResponse();
        biResponse.setChartId(file.getId());
        return ResultUtils.success(biResponse);
    }

    @PostMapping("/gen/async/mq")
    public BaseResponse<BiResponse> genChartByAiAsyncMq(@RequestPart("file") MultipartFile multipartFile,
            GenChartByAiRequest genChartByAiRequest, HttpServletRequest request) {
        String name = genChartByAiRequest.getName();
        String goal = genChartByAiRequest.getGoal();
        String chartType = genChartByAiRequest.getChartType();
        ThrowUtils.throwIf(StringUtils.isBlank(goal), ErrorCode.PARAMS_ERROR, "目标为空");
        ThrowUtils.throwIf(StringUtils.isNotBlank(name) && name.length() > 100, ErrorCode.PARAMS_ERROR, "名称过长");
        long size = multipartFile.getSize();
        String originalFilename = multipartFile.getOriginalFilename();
        final long ONE_MB = 1024 * 1024L;
        ThrowUtils.throwIf(size > ONE_MB, ErrorCode.PARAMS_ERROR, "文件超过 1M");
        String suffix = FileUtil.getSuffix(originalFilename);
        final List<String> validFileSuffixList = Arrays.asList("xlsx", "xls");
        ThrowUtils.throwIf(!validFileSuffixList.contains(suffix), ErrorCode.PARAMS_ERROR, "文件后缀非法");

        User loginUser = userService.getLoginUser(request);
        redisLimiterManager.doRateLimit("genChartByAi_" + loginUser.getId());

        String csvData = ExcelUtils.excelToCsv(multipartFile);

        DataExcelFileDO file = new DataExcelFileDO();
        file.setUserId(loginUser.getId());
        file.setFilename(StringUtils.defaultIfBlank(name, originalFilename));
        file.setFileSuffix(suffix);
        file.setFileSize((int) Math.min(size, Integer.MAX_VALUE));
        file.setConversationId(0L);
        file.setStatus(1);
        boolean saveResult = dataExcelFileService.save(file);
        ThrowUtils.throwIf(!saveResult, ErrorCode.SYSTEM_ERROR, "图表保存失败");
        dataExcelRowService.saveRowsFromUpload(file.getId(), loginUser.getId(), multipartFile);
        DataAnalysisResultDO ar = new DataAnalysisResultDO();
        ar.setFileId(file.getId());
        ar.setUserId(loginUser.getId());
        ar.setConversationId(0L);
        ar.setMetrics(BiChartMetricsJson.buildWithPipeline(goal, chartType, csvData, null, "wait"));
        ar.setStatus(1);
        dataAnalysisResultService.save(ar);

        long newFileId = file.getId();
        chartTaskBloomFilterService.addTaskId(newFileId);
        biMessageProducer.sendMessage(String.valueOf(newFileId));
        log.info("[chart/async/mq] 已落库并投递 MQ，返回任务 id fileId={} userId={}", newFileId, loginUser.getId());
        BiResponse biResponse = new BiResponse();
        biResponse.setChartId(newFileId);
        return ResultUtils.success(biResponse);
    }

    @GetMapping("/gen/async/mq/result")
    public BaseResponse<ChartMqTaskStatusVO> getChartMqTaskResult(@RequestParam long chartId, HttpServletRequest request) {
        ThrowUtils.throwIf(chartId <= 0, ErrorCode.PARAMS_ERROR);
        if (!chartTaskBloomFilterService.mightContainTaskId(chartId)) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "任务不存在");
        }
        User loginUser = userService.getLoginUser(request);
        ChartMqPendingPayload cached = chartMqResultRedisService.getPollResult(chartId);
        if (cached != null) {
            if (!loginUser.getId().equals(cached.getUserId())) {
                throw new BusinessException(ErrorCode.NO_AUTH_ERROR);
            }
            ChartMqTaskStatusVO vo = new ChartMqTaskStatusVO();
            vo.setChartId(chartId);
            vo.setStatus("succeed");
            vo.setGenChart(cached.getGenChart());
            vo.setGenResult(cached.getGenResult());
            return ResultUtils.success(vo);
        }
        ChartRecordVO chart = loadVo(chartId);
        if (chart == null || chart.getId() == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR);
        }
        if (!loginUser.getId().equals(chart.getUserId())) {
            throw new BusinessException(ErrorCode.NO_AUTH_ERROR);
        }
        String st = StringUtils.defaultString(chart.getStatus());
        if ("succeed".equalsIgnoreCase(st) && StringUtils.isNotBlank(chart.getGenChart())) {
            ChartMqPendingPayload payload = new ChartMqPendingPayload();
            payload.setChartId(chartId);
            payload.setUserId(chart.getUserId());
            payload.setGenChart(chart.getGenChart());
            payload.setGenResult(chart.getGenResult());
            chartMqResultRedisService.cachePollResult(payload);
            ChartMqTaskStatusVO vo = new ChartMqTaskStatusVO();
            vo.setChartId(chartId);
            vo.setStatus("succeed");
            vo.setGenChart(chart.getGenChart());
            vo.setGenResult(chart.getGenResult());
            return ResultUtils.success(vo);
        }
        ChartMqTaskStatusVO vo = new ChartMqTaskStatusVO();
        vo.setChartId(chartId);
        vo.setStatus(st);
        vo.setExecMessage(chart.getExecMessage());
        return ResultUtils.success(vo);
    }

    private void handleChartUpdateError(long fileId, String execMessage) {
        DataExcelFileDO uf = new DataExcelFileDO();
        uf.setId(fileId);
        uf.setStatus(3);
        dataExcelFileService.updateById(uf);
        DataAnalysisResultDO ar = dataAnalysisResultService.getByFileId(fileId);
        if (ar != null) {
            ar.setStatus(3);
            ar.setMetrics(BiChartMetricsJson.mergeFailure(ar.getMetrics(), "failed", execMessage));
            dataAnalysisResultService.updateById(ar);
        }
    }

    private ChartRecordVO loadVo(long id) {
        DataExcelFileDO file = dataExcelFileService.getById(id);
        if (file == null) {
            return null;
        }
        return BiChartRecordAdapter.toVo(file, dataAnalysisResultService.getByFileId(id));
    }

    private Page<ChartRecordVO> toVoPage(Page<DataExcelFileDO> filePage) {
        List<Long> ids = filePage.getRecords().stream().map(DataExcelFileDO::getId).collect(Collectors.toList());
        Map<Long, DataAnalysisResultDO> am = batchAnalysisMap(ids);
        Page<ChartRecordVO> voPage = new Page<>(filePage.getCurrent(), filePage.getSize(), filePage.getTotal());
        List<ChartRecordVO> records = filePage.getRecords().stream()
                .map(f -> BiChartRecordAdapter.toVo(f, am.get(f.getId())))
                .collect(Collectors.toList());
        voPage.setRecords(records);
        return voPage;
    }

    private Map<Long, DataAnalysisResultDO> batchAnalysisMap(List<Long> fileIds) {
        if (fileIds == null || fileIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<DataAnalysisResultDO> list = dataAnalysisResultService.lambdaQuery()
                .in(DataAnalysisResultDO::getFileId, fileIds)
                .list();
        Map<Long, DataAnalysisResultDO> map = new HashMap<>();
        for (DataAnalysisResultDO a : list) {
            map.put(a.getFileId(), a);
        }
        return map;
    }

    private LambdaQueryWrapper<DataExcelFileDO> buildFileQuery(ChartQueryRequest chartQueryRequest) {
        LambdaQueryWrapper<DataExcelFileDO> qw = new LambdaQueryWrapper<>();
        if (chartQueryRequest == null) {
            qw.orderByDesc(DataExcelFileDO::getId);
            return qw;
        }
        Long id = chartQueryRequest.getId();
        String name = chartQueryRequest.getName();
        String goal = chartQueryRequest.getGoal();
        String chartType = chartQueryRequest.getChartType();
        Long userId = chartQueryRequest.getUserId();
        String sortField = chartQueryRequest.getSortField();
        String sortOrder = chartQueryRequest.getSortOrder();

        qw.eq(id != null && id > 0, DataExcelFileDO::getId, id);
        qw.like(StringUtils.isNotBlank(name), DataExcelFileDO::getFilename, name);
        qw.eq(ObjectUtils.isNotEmpty(userId), DataExcelFileDO::getUserId, userId);
        if (StringUtils.isNotBlank(goal)) {
            qw.apply("exists (select 1 from data_analysis_result r where r.file_id = data_excel_file.id and r.is_deleted = 0 and r.metrics like {0})",
                    "%" + goal + "%");
        }
        if (StringUtils.isNotBlank(chartType)) {
            qw.apply("exists (select 1 from data_analysis_result r where r.file_id = data_excel_file.id and r.is_deleted = 0 and r.metrics like {0})",
                    "%" + chartType + "%");
        }

        boolean asc = CommonConstant.SORT_ORDER_ASC.equals(sortOrder);
        if (StringUtils.isBlank(sortField)) {
            qw.orderByDesc(DataExcelFileDO::getId);
        } else if ("createTime".equalsIgnoreCase(sortField) && SqlUtils.validSortField(sortField)) {
            qw.orderBy(true, asc, DataExcelFileDO::getCreatedAt);
        } else if ("updateTime".equalsIgnoreCase(sortField) && SqlUtils.validSortField(sortField)) {
            qw.orderBy(true, asc, DataExcelFileDO::getUpdatedAt);
        } else if (SqlUtils.validSortField(sortField)) {
            qw.orderByDesc(DataExcelFileDO::getId);
        } else {
            qw.orderByDesc(DataExcelFileDO::getId);
        }
        return qw;
    }
}

