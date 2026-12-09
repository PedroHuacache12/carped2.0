package com.carped.inventory.hr.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.*;
import java.time.LocalDate;

/**
 * Nombre: firstName + apellidos (la pantalla). fullName sigue aceptándose como alternativa para integraciones simples.
 * documentNumber null = sin cambios (así un usuario sin permiso sobre el documento no lo pisa con el valor enmascarado).
 * Documento: formato según su tipo (DNI 8 dígitos…); celular: 9.
 */
public record EmployeeRequest(@Size(max = 150) String fullName,
                              @Size(max = 80) String firstName, @Size(max = 60) String paternalSurname, @Size(max = 60) String maternalSurname,
                              @Pattern(regexp = "[MF]") String sex,
                              @Pattern(regexp = "DNI|CE|PASAPORTE|PTP|OTRO") String documentType, @Size(max = 20) String documentNumber,
                              @Pattern(regexp = "[0-9]{9}") String phone,
                              @Email @Size(max = 150) String email, @Size(max = 200) String address,
                              @Size(max = 100) String jobTitle, @Size(max = 100) String area,
                              LocalDate hiredOn, @Size(max = 500) String notes) {
    @JsonIgnore @AssertTrue(message = "El número de documento no cumple el formato de su tipo")
    public boolean isDocumentValid() { return com.carped.inventory.common.validation.DocumentType.isValid(documentType, documentNumber); }

    @JsonIgnore @AssertTrue(message = "Indique los nombres y el apellido paterno (o el nombre completo)")
    public boolean isNameGiven() {
        return (firstName != null && !firstName.isBlank() && paternalSurname != null && !paternalSurname.isBlank())
                || (fullName != null && !fullName.isBlank());
    }
}
