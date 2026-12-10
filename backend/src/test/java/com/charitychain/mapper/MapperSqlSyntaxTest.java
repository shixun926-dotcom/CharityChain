package com.charitychain.mapper;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.charitychain.chain.mapper.BlockchainTxMapper;
import com.charitychain.chain.mapper.ChainTaskMapper;
import com.charitychain.donation.mapper.DonationRecordMapper;
import com.charitychain.expense.mapper.ExpenseRecordMapper;
import com.charitychain.project.mapper.CharityProjectMapper;
import com.charitychain.stats.mapper.StatsMapper;
import org.apache.ibatis.builder.annotation.MapperAnnotationBuilder;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Mapper SQL 注解静态解析测试（不连数据库）。
 *
 * <p>验证/统计模块新增了较多 {@code @Select}（含动态 {@code <script>}），
 * 语法错误只有在 MyBatis 构建 SqlSessionFactory 时才会暴露。这里提前用
 * {@link MapperAnnotationBuilder} 解析一遍，让 CI 在「无 MySQL」环境也能拦截
 * 拼错的 SQL，避免等到答辩现场启动失败。</p>
 */
class MapperSqlSyntaxTest {

    @Test
    @DisplayName("新增与修改的 Mapper 接口全部可被 MyBatis 解析")
    void allMappersParse() {
        Class<?>[] mappers = {
                BlockchainTxMapper.class,
                ChainTaskMapper.class,
                DonationRecordMapper.class,
                ExpenseRecordMapper.class,
                CharityProjectMapper.class,
                StatsMapper.class
        };
        for (Class<?> mapper : mappers) {
            MybatisConfiguration configuration = new MybatisConfiguration();
            assertThatCode(() -> new MapperAnnotationBuilder(configuration, mapper).parse())
                    .as(mapper.getSimpleName())
                    .doesNotThrowAnyException();
        }
    }
}
