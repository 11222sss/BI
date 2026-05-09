package com.yupi.springbootinit.mq.bi;

import com.rabbitmq.client.Channel;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.constant.CommonConstant;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.integration.client.AiManager;
import com.yupi.springbootinit.model.dto.chart.ChartMqPendingPayload;
import com.yupi.springbootinit.model.dto.chart.ChartResultStoreMessage;
import com.yupi.springbootinit.model.entity.bi.DataAnalysisResultDO;
import com.yupi.springbootinit.model.entity.bi.DataExcelFileDO;
import com.yupi.springbootinit.service.bi.DataAnalysisResultService;
import com.yupi.springbootinit.service.bi.DataExcelFileService;
import com.yupi.springbootinit.service.bi.DataExcelRowService;
import com.yupi.springbootinit.service.chart.ChartMqResultRedisService;
import com.yupi.springbootinit.service.chartresult.ChartResultStorageService;
import com.yupi.springbootinit.utils.bi.BiChartMetricsJson;
import com.yupi.springbootinit.utils.bi.ChartAiOutputParser;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import jakarta.annotation.Resource;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
@Slf4j
public class BiMessageConsumer {

    @Resource
    private DataExcelFileService dataExcelFileService;

    @Resource
    private DataExcelRowService dataExcelRowService;

    @Resource
    private DataAnalysisResultService dataAnalysisResultService;

    @Resource
    private AiManager aiManager;

    @Resource
    private ChartResultStorageService chartResultStorageService;

    @Resource
    private BiMessageProducer biMessageProducer;

    @Resource
    private ChartMqResultRedisService chartMqResultRedisService;

    @Value("${mq.retry.max-times:3}")
    private int maxRetryTimes;

    @SneakyThrows
    @RabbitListener(queues = {BiMqConstant.BI_QUEUE_NAME}, ackMode = "MANUAL")
    public void receiveMessage(String message, Message amqpMessage, Channel channel, @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag) {
        log.info("receiveMessage message = {}", message);
        try {
            if (StringUtils.isBlank(message)) {
                channel.basicAck(deliveryTag, false);
                return;
            }
            long fileId = Long.parseLong(message);
            DataExcelFileDO file = dataExcelFileService.getById(fileId);
            if (file == null) {
                channel.basicAck(deliveryTag, false);
                return;
            }
            DataAnalysisResultDO analysis = dataAnalysisResultService.getByFileId(fileId);
            if (analysis == null) {
                channel.basicAck(deliveryTag, false);
                return;
            }
            if (analysis.getStatus() != null && analysis.getStatus() == 2
                    && StringUtils.isNotBlank(analysis.getChartConfig())) {
                channel.basicAck(deliveryTag, false);
                return;
            }
            String ps = BiChartMetricsJson.readPipelineStatus(analysis.getMetrics());
            boolean allow = "wait".equalsIgnoreCase(ps) || "failed".equalsIgnoreCase(ps)
                    || (analysis.getStatus() != null && analysis.getStatus() == 3);
            if (!allow) {
                channel.basicAck(deliveryTag, false);
                return;
            }
            analysis.setMetrics(BiChartMetricsJson.mergePipeline(analysis.getMetrics(), "running"));
            boolean updated = dataAnalysisResultService.updateById(analysis);
            if (!updated) {
                channel.basicAck(deliveryTag, false);
                return;
            }
            analysis = dataAnalysisResultService.getByFileId(fileId);
            log.info("[chart/mq] 开始调用大模型 fileId={}", fileId);
            String result = aiManager.doChat(CommonConstant.BI_MODEL_ID, buildUserInput(file, analysis));
            log.info("[chart/mq] 大模型返回，开始解析 fileId={}", fileId);
            ChartAiOutputParser.Parsed parsed = ChartAiOutputParser.parse(result);
            persistGeneratedChart(file, parsed);
            channel.basicAck(deliveryTag, false);
        } catch (Exception e) {
            handleRetryOrFail(message, amqpMessage, channel, deliveryTag, e);
        }
    }

    private void persistGeneratedChart(DataExcelFileDO file, ChartAiOutputParser.Parsed parsed) {
        String genChart = parsed.getGenChart();
        String genResult = parsed.getGenResult();
        if (StringUtils.isBlank(genChart) || StringUtils.isBlank(genResult)) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "AI 生成错误：图表或结论为空");
        }
        chartResultStorageService.storeChartResult(file.getId(), file.getUserId(), genChart);
        ChartResultStoreMessage storeMessage = new ChartResultStoreMessage();
        storeMessage.setChartId(file.getId());
        storeMessage.setUserId(file.getUserId());
        storeMessage.setGenChart(genChart);
        storeMessage.setMsgKey(UUID.randomUUID().toString().replace("-", ""));
        biMessageProducer.sendChartResultStoreMessage(storeMessage);

        DataAnalysisResultDO analysis = dataAnalysisResultService.getByFileId(file.getId());
        if (analysis == null) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "分析记录不存在");
        }
        analysis.setChartConfig(genChart);
        analysis.setAnalysis(genResult);
        analysis.setSummary(StringUtils.trimToNull(parsed.getSummary()));
        analysis.setSuggestions(StringUtils.trimToNull(parsed.getSuggestions()));
        analysis.setStatus(2);
        analysis.setMetrics(BiChartMetricsJson.mergePipeline(analysis.getMetrics(), "succeed"));
        boolean updateResult = dataAnalysisResultService.updateById(analysis);
        if (!updateResult) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "更新图表成功状态失败");
        }
        DataExcelFileDO uf = new DataExcelFileDO();
        uf.setId(file.getId());
        uf.setStatus(2);
        dataExcelFileService.updateById(uf);

        ChartMqPendingPayload cachePayload = new ChartMqPendingPayload();
        cachePayload.setChartId(file.getId());
        cachePayload.setUserId(file.getUserId());
        cachePayload.setGenChart(genChart);
        cachePayload.setGenResult(genResult);
        chartMqResultRedisService.cachePollResult(cachePayload);
    }

    private String buildUserInput(DataExcelFileDO file, DataAnalysisResultDO analysis) {
        String goal = BiChartMetricsJson.readGoal(analysis.getMetrics());
        String chartType = BiChartMetricsJson.readChartType(analysis.getMetrics());
        String csvData = StringUtils.defaultString(BiChartMetricsJson.readSourceCsv(analysis.getMetrics()));
        if (StringUtils.isBlank(csvData) && file != null && file.getId() != null) {
            csvData = StringUtils.defaultString(dataExcelRowService.buildCsvFromStoredRows(file.getId()));
        }

        StringBuilder userInput = new StringBuilder();
        userInput.append("分析需求：").append("\n");
        String userGoal = goal;
        if (StringUtils.isNotBlank(chartType)) {
            userGoal += "，请使用" + chartType;
        }
        userInput.append(userGoal).append("\n");
        userInput.append("原始数据：").append("\n");
        userInput.append(csvData).append("\n");
        return userInput.toString();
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

    private void handleRetryOrFail(String message, Message amqpMessage, Channel channel, long deliveryTag, Exception exception) {
        try {
            Long fileId = parseFileId(message);
            int retryTimes = extractRetryTimes(amqpMessage);
            if (retryTimes >= maxRetryTimes) {
                if (fileId != null) {
                    handleChartUpdateError(fileId, "重试超限: " + exception.getMessage());
                }
                biMessageProducer.sendToFailQueue(BiMqConstant.BI_ROUTING_FAIL_KEY, message);
                channel.basicAck(deliveryTag, false);
                log.error("bi consume failed and sent to fail queue, retryTimes={}, fileId={}", retryTimes, fileId, exception);
                return;
            }
            channel.basicNack(deliveryTag, false, false);
            log.warn("bi consume failed, waiting retry, retryTimes={}, fileId={}, err={}", retryTimes, fileId, exception.getMessage());
        } catch (Exception ackEx) {
            log.error("bi retry ack handling failed, message={}", message, ackEx);
        }
    }

    private Long parseFileId(String message) {
        try {
            return StringUtils.isBlank(message) ? null : Long.parseLong(message);
        } catch (Exception e) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private int extractRetryTimes(Message amqpMessage) {
        if (amqpMessage == null || amqpMessage.getMessageProperties() == null) {
            return 0;
        }
        Object xDeathObj = amqpMessage.getMessageProperties().getHeaders().get("x-death");
        if (!(xDeathObj instanceof List)) {
            return 0;
        }
        long count = 0L;
        for (Object item : (List<?>) xDeathObj) {
            if (!(item instanceof Map)) {
                continue;
            }
            Map<String, Object> death = (Map<String, Object>) item;
            Object queue = death.get("queue");
            if (queue == null || !String.valueOf(queue).contains(BiMqConstant.BI_QUEUE_NAME)) {
                continue;
            }
            Object c = death.get("count");
            if (c instanceof Long) {
                count = Math.max(count, (Long) c);
            } else if (c instanceof Integer) {
                count = Math.max(count, ((Integer) c).longValue());
            }
        }
        return (int) count;
    }
}

