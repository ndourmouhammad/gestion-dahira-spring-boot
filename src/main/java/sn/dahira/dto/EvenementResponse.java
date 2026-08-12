package sn.dahira.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@AllArgsConstructor
public class EvenementResponse {

    private Long id;
    private String titre;
    private LocalDate date;
    private String lieu;
    private int nombreParticipants;
}