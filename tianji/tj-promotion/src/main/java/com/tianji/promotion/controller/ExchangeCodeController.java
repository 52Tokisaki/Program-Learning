package com.tianji.promotion.controller;


import com.tianji.common.domain.dto.PageDTO;
import com.tianji.promotion.domain.query.query.ExchangeCodeQuery;
import com.tianji.promotion.domain.vo.ExchangeCodeVO;
import com.tianji.promotion.service.IExchangeCodeService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import org.springframework.web.bind.annotation.RestController;

/**
 * <p>
 * 兑换码 前端控制器
 * </p>
 *
 * @author lesama
 * @since 2026-12-21
 */
@RestController
@RequestMapping("/codes")
@Api(tags = "兑换码管理")
@RequiredArgsConstructor
public class ExchangeCodeController {

    private final IExchangeCodeService exchangeCodeService;

    @GetMapping("/page")
    @ApiOperation("分页查询兑换码")
    public PageDTO<ExchangeCodeVO> queryExchangeCodeByPage(ExchangeCodeQuery query) {
        return exchangeCodeService.queryExchangeCodeByPage(query);
    }
}
