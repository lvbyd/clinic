package com.clinic.module.auth.service;

import com.clinic.module.auth.dto.LoginDTO;
import com.clinic.module.auth.dto.LoginVO;
import com.clinic.module.auth.dto.UserVO;

public interface AuthService {

    LoginVO login(LoginDTO dto);

    UserVO current(Long userId);
}
