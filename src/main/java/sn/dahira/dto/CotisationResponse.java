package sn.dahira.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@AllArgsConstructor
public class CotisationResponse {

    private Long id;
    private Long membreId;
    private BigDecimal montant;
    private LocalDate date;
    private boolean enRetard;
}