package xyz.zhangxiuyan.manage.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * 文件绑定业务请求。将 pending 状态的文件绑定到具体业务。
 */
public record FileBindDTO(
        @NotNull(message = "{business.file.id.required}")
        Long fileId,

        @NotBlank(message = "{business.file.business.type.required}")
        @Pattern(regexp = "^[a-zA-Z0-9_-]{1,50}$", message = "{business.file.business.type.invalid}")
        String businessType,

        @NotNull(message = "{business.file.business.id.required}")
        Long businessId
) {
}
