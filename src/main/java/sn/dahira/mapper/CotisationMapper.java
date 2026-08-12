package sn.dahira.mapper;

import sn.dahira.dto.CotisationResponse;
import sn.dahira.entity.Cotisation;

public class CotisationMapper {

    public static CotisationResponse toResponse(Cotisation cotisation) {
        return new CotisationResponse(
                cotisation.getId(),
                cotisation.getMembre().getId(),
                cotisation.getMontant(),
                cotisation.getDate(),
                cotisation.isEnRetard()
        );
    }
}