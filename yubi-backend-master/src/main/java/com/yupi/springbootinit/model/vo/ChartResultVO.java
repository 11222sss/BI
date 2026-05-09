package com.yupi.springbootinit.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * ChartResult 视图对象（VO）：返回给前端使用。
 */
@Data
public class ChartResultVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long chartId;

    private String genChart;

    private Date createTime;

    private Date updateTime;
}

