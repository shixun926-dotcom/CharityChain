package com.charitychain.project.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.charitychain.project.entity.ProjectProgress;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface ProjectProgressMapper extends BaseMapper<ProjectProgress> {

    @Select("""
            SELECT * FROM project_progress WHERE project_id = #{projectId}
             ORDER BY published_at DESC, id DESC
            """)
    List<ProjectProgress> selectByProject(@Param("projectId") Long projectId);
}
