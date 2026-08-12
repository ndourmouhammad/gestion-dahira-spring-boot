package sn.dahira.mapper;

import sn.dahira.dto.EvenementRequest;
import sn.dahira.dto.EvenementResponse;
import sn.dahira.entity.Evenement;

public class EvenementMapper {

    public static Evenement toEntity(EvenementRequest request) {
        Evenement evenement = new Evenement();
        evenement.setTitre(request.getTitre());
        evenement.setDate(request.getDate());
        evenement.setLieu(request.getLieu());
        return evenement;
    }

    public static EvenementResponse toResponse(Evenement evenement) {
        return new EvenementResponse(
                evenement.getId(),
                evenement.getTitre(),
                evenement.getDate(),
                evenement.getLieu(),
                evenement.getMembres().size()
        );
    }
}