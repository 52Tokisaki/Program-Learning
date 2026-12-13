package com.tianji.learning.constants;

public interface RedisConstants {
    /*
    * 签到记录key的前缀： sign:uid:2:202612
    * */
    String SIGN_RECORD_KEY_PREFIX = "sign:uid:";

    /*
     * 积分排行榜key的前缀： boards:202612
     * */
    String POINTS_BOARD_KEY_PREFIX = "boards:";
}
