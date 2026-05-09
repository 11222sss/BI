package com.yupi.springbootinit.utils;

import cn.hutool.core.collection.CollUtil;
import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.support.ExcelTypeEnum;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Excel 相关工具类
 */
@Slf4j
public class ExcelUtils {

    /** 与上传接口一致，防止超大表拖垮内存与数据库 */
    public static final int MAX_PERSIST_ROWS = 10000;

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    /**
     * 根据文件名后缀解析 Excel 类型（xlsx / xls）
     */
    public static ExcelTypeEnum resolveExcelType(MultipartFile multipartFile) {
        if (multipartFile == null || StringUtils.isBlank(multipartFile.getOriginalFilename())) {
            return ExcelTypeEnum.XLSX;
        }
        String name = multipartFile.getOriginalFilename().toLowerCase();
        if (name.endsWith(".xls") && !name.endsWith(".xlsx")) {
            return ExcelTypeEnum.XLS;
        }
        return ExcelTypeEnum.XLSX;
    }

    /**
     * excel 转 csv
     *
     * @param multipartFile
     * @return
     */
    public static String excelToCsv(MultipartFile multipartFile) {
        List<Map<Integer, String>> list = readSheetAsIntegerKeyMaps(multipartFile);
        if (CollUtil.isEmpty(list)) {
            return "";
        }
        // 转换为 csv
        StringBuilder stringBuilder = new StringBuilder();
        Map<Integer, String> headerMap = list.get(0);
        List<String> headerList = headerMap.values().stream().filter(ObjectUtils::isNotEmpty).collect(Collectors.toList());
        stringBuilder.append(StringUtils.join(headerList, ",")).append("\n");
        for (int i = 1; i < list.size(); i++) {
            Map<Integer, String> dataMap = list.get(i);
            List<String> dataList = dataMap.values().stream().filter(ObjectUtils::isNotEmpty).collect(Collectors.toList());
            stringBuilder.append(StringUtils.join(dataList, ",")).append("\n");
        }
        return stringBuilder.toString();
    }

    /**
     * 同步读取整张表为「行号 -> 列索引 -> 单元格字符串」；首行作为表头参与后续行 JSON 的列名。
     */
    public static List<Map<Integer, String>> readSheetAsIntegerKeyMaps(MultipartFile multipartFile) {
        if (multipartFile == null) {
            return Collections.emptyList();
        }
        ExcelTypeEnum type = resolveExcelType(multipartFile);
        try {
            return EasyExcel.read(multipartFile.getInputStream())
                    .excelType(type)
                    .sheet()
                    .headRowNumber(0)
                    .doReadSync();
        } catch (IOException e) {
            log.error("表格处理错误", e);
            return Collections.emptyList();
        }
    }

    /**
     * 将数据行转为「列名 -> 值」JSON 字符串列表（不含表头行）。rowNum 为表内行号（从 1 起，与 Excel 行号一致）。
     */
    public static List<ExcelJsonRow> buildJsonRowsForPersist(List<Map<Integer, String>> sheetRows) {
        if (CollUtil.isEmpty(sheetRows) || sheetRows.size() < 2) {
            return Collections.emptyList();
        }
        Map<Integer, String> headerMap = sheetRows.get(0);
        List<ExcelJsonRow> out = new ArrayList<>();
        int maxData = Math.min(sheetRows.size() - 1, MAX_PERSIST_ROWS);
        for (int i = 1; i <= maxData; i++) {
            Map<Integer, String> dataMap = sheetRows.get(i);
            LinkedHashMap<String, String> rowJson = new LinkedHashMap<>();
            for (Map.Entry<Integer, String> e : headerMap.entrySet()) {
                Integer col = e.getKey();
                String colName = StringUtils.trimToEmpty(e.getValue());
                if (StringUtils.isBlank(colName)) {
                    colName = "列" + col;
                }
                String cell = dataMap == null ? "" : StringUtils.defaultString(dataMap.get(col));
                rowJson.put(colName, cell);
            }
            int excelRowNum = i + 1;
            out.add(new ExcelJsonRow(excelRowNum, GSON.toJson(rowJson)));
        }
        return out;
    }

    public record ExcelJsonRow(int rowNum, String rowDataJson) {
    }

    public static void main(String[] args) {
        excelToCsv(null);
    }
}
