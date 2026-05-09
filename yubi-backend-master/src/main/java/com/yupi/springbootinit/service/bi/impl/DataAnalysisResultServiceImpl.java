package com.yupi.springbootinit.service.bi.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yupi.springbootinit.mapper.DataAnalysisResultMapper;
import com.yupi.springbootinit.model.entity.bi.DataAnalysisResultDO;
import com.yupi.springbootinit.service.bi.DataAnalysisResultService;
import org.springframework.stereotype.Service;

@Service
public class DataAnalysisResultServiceImpl extends ServiceImpl<DataAnalysisResultMapper, DataAnalysisResultDO>
        implements DataAnalysisResultService {

    @Override
    public DataAnalysisResultDO getByFileId(Long fileId) {
        if (fileId == null || fileId <= 0) {
            return null;
        }
        return lambdaQuery().eq(DataAnalysisResultDO::getFileId, fileId).one();
    }
}
