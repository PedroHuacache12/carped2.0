package com.carped.inventory.identity.dto;

import jakarta.validation.constraints.*;
import java.util.Set;

/** password es opcional: si viene, se restablece la contraseña y se cierran todas las sesiones.
 *  Los datos personales reemplazan a los guardados (null = vacío). */
public record UserUpdateRequest(boolean active, @NotEmpty Set<String> roles, Long employeeId,
                                @Size(min = 10, max = 72) String password,
                                @Size(max = 80) String firstName, @Size(max = 60) String paternalSurname, @Size(max = 60) String maternalSurname,
                                @Pattern(regexp = "[MF]") String sex, @Pattern(regexp = "DNI|CE|PASAPORTE|PTP|OTRO") String documentType, @Size(max = 20) String documentNumber,
                                @Pattern(regexp = "[0-9]{9}") String phone, @Size(max = 200) String address, @Pattern(regexp = "[a-z0-9._-]{3,30}", message = "Usuario: 3 a 30 caracteres en minúscula, números, punto, guion o guion bajo") String username,
                                Set<String> extraPermissions, Set<String> deniedPermissions) {
    @com.fasterxml.jackson.annotation.JsonIgnore @AssertTrue(message = "El número de documento no cumple el formato de su tipo")
    public boolean isDocumentValid() { return com.carped.inventory.common.validation.DocumentType.isValid(documentType, documentNumber); }
}
