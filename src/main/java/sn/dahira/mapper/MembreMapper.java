package sn.dahira.mapper;

import sn.dahira.dto.MembreRequest;
import sn.dahira.dto.MembreResponse;
import sn.dahira.entity.Membre;

import java.time.LocalDate;

public class MembreMapper {

    public static Membre toEntity(MembreRequest request) {
        Membre membre = new Membre();
        membre.setNom(request.getNom());
        membre.setPrenom(request.getPrenom());
        membre.setTelephone(request.getTelephone());
        membre.setDateAdhesion(LocalDate.now());
        return membre;
    }

    public static void updateEntity(Membre membre, MembreRequest request) {
        membre.setNom(request.getNom());
        membre.setPrenom(request.getPrenom());
        membre.setTelephone(request.getTelephone());
    }

    public static MembreResponse toResponse(Membre membre) {
        return new MembreResponse(
                membre.getId(),
                membre.getNom(),
                membre.getPrenom(),
                membre.getTelephone(),
                membre.getDateAdhesion()
        );
    }
}