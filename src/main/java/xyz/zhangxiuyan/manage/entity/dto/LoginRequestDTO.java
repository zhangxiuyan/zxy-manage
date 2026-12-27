package xyz.zhangxiuyan.manage.entity.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * Login request DTO - client provides exactly one of userCode / email / mobile plus password.
 */
@Data
public class LoginRequestDTO {

    private String userCode;

    private String email;

    private String mobile;

    @NotBlank(message = "{business.user.password.required}")
    private String password;

}
