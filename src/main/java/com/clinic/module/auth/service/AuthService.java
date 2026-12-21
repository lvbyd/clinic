package com.clinic.module.auth.service;

import com.clinic.module.auth.dto.ChangePasswordDTO;
import com.clinic.module.auth.dto.LoginDTO;
import com.clinic.module.auth.dto.LoginVO;
import com.clinic.module.auth.dto.RegisterDTO;
import com.clinic.module.auth.dto.ResetPasswordDTO;
import com.clinic.module.auth.dto.UserVO;

public interface AuthService {

    LoginVO login(LoginDTO dto);

    LoginVO register(RegisterDTO dto);

    void resetPatientPassword(ResetPasswordDTO dto);

    void changeOwnPassword(Long userId, ChangePasswordDTO dto);

    UserVO current(Long userId);
}
