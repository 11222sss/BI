package com.yupi.springbootinit.service.bi.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yupi.springbootinit.mapper.DataExcelFileMapper;
import com.yupi.springbootinit.model.entity.bi.DataExcelFileDO;
import com.yupi.springbootinit.service.bi.DataExcelFileService;
import org.springframework.stereotype.Service;

@Service
public class DataExcelFileServiceImpl extends ServiceImpl<DataExcelFileMapper, DataExcelFileDO>
        implements DataExcelFileService {
}
