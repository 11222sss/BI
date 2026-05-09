package com.yupi.springbootinit.service.bi;

import com.baomidou.mybatisplus.extension.service.IService;
import com.yupi.springbootinit.model.entity.bi.DataAnalysisResultDO;

/**
 * AI 数据分析结果表
 */
public interface DataAnalysisResultService extends IService<DataAnalysisResultDO> {

    /**
     * 按 Excel 文件主键取分析行（uk_file_id 下一行）。
     */
    DataAnalysisResultDO getByFileId(Long fileId);
}
