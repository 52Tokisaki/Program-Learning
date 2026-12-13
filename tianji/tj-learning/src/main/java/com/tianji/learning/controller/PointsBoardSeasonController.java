package com.tianji.learning.controller;


import com.tianji.learning.domain.vo.PointsBoardSeasonVO;
import com.tianji.learning.service.IPointsBoardSeasonService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * <p>
 *  前端控制器
 * </p>
 *
 * @author lesama
 * @since 2026-12-13
 */
@RestController
@RequestMapping("/borders/seasons")
@Api(tags = "积分榜赛季管理")
@RequiredArgsConstructor
public class PointsBoardSeasonController {
    private final IPointsBoardSeasonService pointsBoardSeasonService;

    @GetMapping("/list")
    @ApiOperation("获取积分榜赛季列表")
    public List<PointsBoardSeasonVO> queryPointsBoardSeasonList() {
        return pointsBoardSeasonService.queryPointsBoardSeasonList();
    }
}
