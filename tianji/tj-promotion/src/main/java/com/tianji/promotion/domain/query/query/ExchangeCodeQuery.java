package com.tianji.promotion.domain.query.query;

import com.tianji.common.domain.query.PageQuery;
import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

@EqualsAndHashCode(callSuper = true)
@Data
@ApiModel(description = "兑换码查询参数")
@Accessors(chain = true)
public class ExchangeCodeQuery extends PageQuery {

    @ApiModelProperty("优惠券id")
    private Long couponId;

    @ApiModelProperty("兑换码状态，1：未兑换，2：已兑换")
    private Integer status;
}