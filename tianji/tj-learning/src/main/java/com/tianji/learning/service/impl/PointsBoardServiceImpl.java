package com.tianji.learning.service.impl;

import com.tianji.api.client.user.UserClient;
import com.tianji.api.dto.user.UserDTO;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.DateUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.learning.constants.RedisConstants;
import com.tianji.learning.domain.po.PointsBoard;
import com.tianji.learning.domain.query.PointsBoardQuery;
import com.tianji.learning.domain.vo.PointsBoardItemVO;
import com.tianji.learning.domain.vo.PointsBoardVO;
import com.tianji.learning.mapper.PointsBoardMapper;
import com.tianji.learning.service.IPointsBoardService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.BoundZSetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * <p>
 * 学霸天梯榜 服务实现类
 * </p>
 *
 * @author lesama
 * @since 2026-12-13
 */
@Service
@RequiredArgsConstructor
public class PointsBoardServiceImpl extends ServiceImpl<PointsBoardMapper, PointsBoard> implements IPointsBoardService {

    private final StringRedisTemplate redisTemplate;
    private final UserClient userClient;

    @Override
    public PointsBoardVO queryPointsBoardBySeason(PointsBoardQuery query) {
        Long season = query.getSeason();
        boolean isCurrent = season == null || season == 0;
        // 获取Redis key
        LocalDateTime now = LocalDateTime.now();
        String key = RedisConstants.POINTS_BOARD_KEY_PREFIX + now.format(DateUtils.POINTS_BOARD_SUFFIX_FORMATTER);
        // 查询我的积分排名
        PointsBoard myBoard = isCurrent ? queryMyCurrentBoard(key) : queryMyHistoryBoard(season);
        // 查询榜单信息
        List<PointsBoard> boardList = isCurrent ? queryCurrentBoardList(key, query.getPageNo(), query.getPageSize()) : queryHistoryBoardList(query);
        // 封装VO
        PointsBoardVO vo = new PointsBoardVO();
        if (myBoard != null) {
            vo.setRank(myBoard.getRank());
            vo.setPoints(myBoard.getPoints());
        }
        if (CollUtils.isEmpty(boardList)) {
            return vo;
        }
        // 获取用户和昵称映射关系
        Set<Long> userIds = boardList.stream().map(PointsBoard::getUserId).collect(Collectors.toSet());
        List<UserDTO> userList = userClient.queryUserByIds(userIds);
        Map<Long, String> userMap = userList.stream().collect(Collectors.toMap(UserDTO::getId, UserDTO::getName));
        List<PointsBoardItemVO> items = new ArrayList<>(boardList.size());
        for (PointsBoard pointsBoard : boardList) {
            PointsBoardItemVO item = new PointsBoardItemVO();
            item.setRank(pointsBoard.getRank());
            item.setPoints(pointsBoard.getPoints());
            item.setName(userMap.get(pointsBoard.getUserId()));
            items.add(item);
        }
        vo.setBoardList(items);
        return vo;
    }

    @Override
    public void createPointsBoardTable(Integer id) {
        getBaseMapper().createPointsBoardTable("points_board_" + id);
    }

    private List<PointsBoard> queryHistoryBoardList(PointsBoardQuery query) {
        return null;
    }

    @Override
    public List<PointsBoard> queryCurrentBoardList(String key, Integer pageNo, Integer pageSize) {
        // 计算分页条件
        int from = (pageNo - 1) * pageSize;
        Set<ZSetOperations.TypedTuple<String>> tuples = redisTemplate.opsForZSet().reverseRangeWithScores(key, from, from + pageSize - 1);
        if (CollUtils.isEmpty(tuples)) {
            return CollUtils.emptyList();
        }

        int rank = from + 1;
        List<PointsBoard> list = new ArrayList<>(tuples.size());
        for (ZSetOperations.TypedTuple<String> tuple : tuples) {
            String userId = tuple.getValue();
            Double points = tuple.getScore();
            if (userId == null || points == null) {
                continue;
            }
            PointsBoard board = new PointsBoard();
            board.setRank(rank++);
            board.setUserId(Long.valueOf(userId));
            board.setPoints(points.intValue());
            list.add(board);
        }
        return list;
    }

    private PointsBoard queryMyHistoryBoard(Long season) {
        return null;
    }

    private PointsBoard queryMyCurrentBoard(String key) {
        // 获取当前用户id
        String userId = UserContext.getUser().toString();
        BoundZSetOperations<String, String> ops = redisTemplate.boundZSetOps(key);
        // 获取当前用户积分
        Double points = ops.score(userId);
        // 获取当前用户排名
        Long rank = ops.reverseRank(userId);
        // 封装返回
        PointsBoard myBoard = new PointsBoard();
        myBoard.setPoints(points != null ? points.intValue() : 0);
        myBoard.setRank(rank != null ? rank.intValue() + 1 : 0);
        return myBoard;
    }
}
