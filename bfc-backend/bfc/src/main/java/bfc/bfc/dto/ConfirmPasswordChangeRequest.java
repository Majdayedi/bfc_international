package bfc.bfc.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ConfirmPasswordChangeRequest {

    @NotBlank(message = "Code is required")
    private String code;
}
