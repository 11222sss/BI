package com.yupi.springbootinit.service.bi.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.yupi.springbootinit.mapper.DataExcelRowMapper;
import com.yupi.springbootinit.model.entity.bi.DataExcelRowDO;
import com.yupi.springbootinit.service.bi.DataExcelRowService;
import com.yupi.springbootinit.utils.ExcelUtils;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class DataExcelRowServiceImpl extends ServiceImpl<DataExcelRowMapper, DataExcelRowDO>
        implements DataExcelRowService {

    @Override
    public void saveRowsFromUpload(Long fileId, Long userId, MultipartFile multipartFile) {
        if (fileId == null || userId == null || multipartFile == null || multipartFile.isEmpty()) {
            return;
        }
        List<Map<Integer, String>> sheet = ExcelUtils.readSheetAsIntegerKeyMaps(multipartFile);
        List<ExcelUtils.ExcelJsonRow> jsonRows = ExcelUtils.buildJsonRowsForPersist(sheet);
        removeByFileId(fileId);
        if (jsonRows.isEmpty()) {
            return;
        }
        List<DataExcelRowDO> batch = new ArrayList<>(jsonRows.size());
        for (ExcelUtils.ExcelJsonRow jr : jsonRows) {
            DataExcelRowDO row = new DataExcelRowDO();
            row.setFileId(fileId);
            row.setUserId(userId);
            row.setRowNum(jr.rowNum());
            row.setRowData(jr.rowDataJson());
            row.setIsDeleted(0);
            batch.add(row);
        }
        boolean ok = saveBatch(batch, 500);
        if (!ok) {
            log.warn("data_excel_row saveBatch returned false fileId={}", fileId);
        }
    }

    @Override
    public String buildCsvFromStoredRows(Long fileId) {
        if (fileId == null) {
            return "";
        }
        List<DataExcelRowDO> rows = lambdaQuery()
                .eq(DataExcelRowDO::getFileId, fileId)
                .orderByAsc(DataExcelRowDO::getRowNum)
                .list();
        if (rows.isEmpty()) {
            return "";
        }
        LinkedHashSet<String> headerOrder = new LinkedHashSet<>();
        List<JsonObject> parsed = new ArrayList<>();
        for (DataExcelRowDO r : rows) {
            if (StringUtils.isBlank(r.getRowData())) {
                continue;
            }
            try {
                JsonElement el = JsonParser.parseString(r.getRowData());
                if (!el.isJsonObject()) {
                    continue;
                }
                JsonObject o = el.getAsJsonObject();
                parsed.add(o);
                for (String k : o.keySet()) {
                    headerOrder.add(k);
                }
            } catch (Exception ignored) {
                // skip bad row
            }
        }
        if (parsed.isEmpty()) {
            return "";
        }
        List<String> headers = new ArrayList<>(headerOrder);
        StringBuilder sb = new StringBuilder();
        sb.append(String.join(",", escapeCsvFields(headers))).append("\n");
        for (JsonObject o : parsed) {
            List<String> line = new ArrayList<>();
            for (String h : headers) {
                JsonElement v = o.get(h);
                line.add(v == null || v.isJsonNull() ? "" : v.getAsString());
            }
            sb.append(String.join(",", escapeCsvFields(line))).append("\n");
        }
        return sb.toString();
    }

    private static List<String> escapeCsvFields(List<String> fields) {
        List<String> out = new ArrayList<>(fields.size());
        for (String f : fields) {
            String s = f == null ? "" : f;
            if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
                s = "\"" + s.replace("\"", "\"\"") + "\"";
            }
            out.add(s);
        }
        return out;
    }

    @Override
    public void removeByFileId(Long fileId) {
        if (fileId == null) {
            return;
        }
        lambdaUpdate().eq(DataExcelRowDO::getFileId, fileId).remove();
    }
}
