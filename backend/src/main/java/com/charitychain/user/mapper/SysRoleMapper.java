package com.charitychain.user.mapper;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 角色字典 Mapper。权限点存于 {@code sys_role.permissions}（JSON 数组字符串）。
 */
public interface SysRoleMapper {

    @Select("SELECT permissions FROM sys_role WHERE code = #{code}")
    String selectPermissionsJson(@Param("code") String code);

    /** 解析某角色的权限点列表；角色不存在返回空表。 */
    default List<String> selectPermissions(String code) {
        String json = selectPermissionsJson(code);
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            return mapper.readValue(json, mapper.getTypeFactory().constructCollectionType(List.class, String.class));
        } catch (Exception ex) {
            // 权限点格式错误属于配置问题，宁可保守地不给权限也不抛 500
            return List.of();
        }
    }
}
