package sn.dahira.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class CotisationRequest {

    @NotNull(message = "Veuillez indiquer un membre")
    private Long membreId;

    @NotNull(message = "Le montant est obligatoire")
    @DecimalMin(value = "1000", message = "Le montant doit être d'au moins 1000 FCFA")
    private BigDecimal montant;
}