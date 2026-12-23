package com.tianji.promotion.utils;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CodeUtilTest {

    @Test
    public void testGenerateCode() {
        for (int i = 5000; i < 10000; i++) {
            String code = CodeUtil.generateCode(i, 1000);
            System.out.println("code: " + code);
            long result = CodeUtil.parseCode(code);
            System.out.println("result: " + result);
        }
    }

}