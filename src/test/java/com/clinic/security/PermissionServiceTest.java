package com.clinic.security;
import com.clinic.module.system.entity.*; import com.clinic.module.system.mapper.*;
import org.junit.jupiter.api.Test; import java.util.List;
import static org.junit.jupiter.api.Assertions.*; import static org.mockito.ArgumentMatchers.any; import static org.mockito.Mockito.*;
class PermissionServiceTest {
    @Test void readsCodesAndMenusSeparately() {
        SysPermissionMapper pm=mock(SysPermissionMapper.class); SysRolePermissionMapper rpm=mock(SysRolePermissionMapper.class); SysRoleMapper rm=mock(SysRoleMapper.class);
        SysRole role=new SysRole(); role.setId(1L); role.setRoleCode("doctor");
        SysPermission menu=new SysPermission(); menu.setId(1L); menu.setPermCode("menu:clinic"); menu.setPermName("医生接诊"); menu.setPermType(1); menu.setPath("/clinic/queue");
        SysPermission api=new SysPermission(); api.setId(2L); api.setPermCode("clinic:view"); api.setPermName("查看接诊"); api.setPermType(3);
        SysRolePermission relation=new SysRolePermission(); relation.setPermissionId(1L);
        when(rm.selectOne(any())).thenReturn(role); when(pm.selectCount(any())).thenReturn(2L);
        when(rpm.selectList(any())).thenReturn(List.of(relation));
        when(pm.selectList(any())).thenReturn(List.of(menu,api));
        PermissionService service=new PermissionService(pm,rpm,rm);
        assertEquals(List.of("clinic:view"),service.permissionCodesOf("doctor"));
        assertEquals(1,service.menusOf("doctor").size());
    }
}
