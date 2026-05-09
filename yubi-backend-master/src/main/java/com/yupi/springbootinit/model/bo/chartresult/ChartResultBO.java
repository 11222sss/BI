package com.yupi.springbootinit.model.bo.chartresult;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * ChartResult 业务对象（BO）：承载业务层组合后的结果。
 */
@Data
public class ChartResultBO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long chartId;

    private Long userId;

    private String genChart;

    private Date createTime;

    private Date updateTime;
}

