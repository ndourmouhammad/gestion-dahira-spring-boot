package sn.dahira.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@AllArgsConstructor
public class MembreResponse {

    private Long id;
    private String nom;
    private String prenom;
    private String telephone;
    private LocalDate dateAdhesion;
}