package com.tianji.learning.controller;

import com.tianji.learning.domain.vo.SignResultVO;
import com.tianji.learning.service.ISignRecordService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Api(tags = "签到记录相关接口")
@RestController
@RequestMapping("sign-records")
@RequiredArgsConstructor
public class SignRecordController {

    private final ISignRecordService signRecordService;

    @PostMapping
    @ApiOperation("签到接口")
    public SignResultVO addSignRecord() {
        return signRecordService.addSignRecord();

    }

    @GetMapping
    @ApiOperation("查询当月签到记录")
    public List<Integer> getSignRecords() {
        return signRecordService.getSignRecords();
    }
}
