package com.yupi.springbootinit.service.bi;

import com.baomidou.mybatisplus.extension.service.IService;
import com.yupi.springbootinit.model.entity.bi.DataExcelRowDO;
import org.springframework.web.multipart.MultipartFile;

/**
 * Excel 原始行落库（data_excel_row）
 */
public interface DataExcelRowService extends IService<DataExcelRowDO> {

    /**
     * 解析上传文件并写入行表（先按 file_id 清理旧行再批量插入）
     */
    void saveRowsFromUpload(Long fileId, Long userId, MultipartFile multipartFile);

    /**
     * 按行表重建 CSV，供 MQ 消费等场景在 metrics 未带 sourceCsv 时使用
     */
    String buildCsvFromStoredRows(Long fileId);

    /**
     * 删除图表/文件时级联清理行数据（逻辑删除）
     */
    void removeByFileId(Long fileId);
}
