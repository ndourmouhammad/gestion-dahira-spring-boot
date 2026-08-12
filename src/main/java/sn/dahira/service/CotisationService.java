package sn.dahira.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.dahira.entity.Cotisation;
import sn.dahira.entity.Membre;
import sn.dahira.exception.EntiteIntrouvableException;
import sn.dahira.repository.CotisationRepository;
import sn.dahira.repository.MembreRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class CotisationService {

    private static final BigDecimal MONTANT_MINIMUM = new BigDecimal("1000");
    private static final int JOUR_LIMITE = 10;

    @Autowired
    private MembreRepository membreRepository;

    @Autowired
    private CotisationRepository cotisationRepository;

    @Transactional(rollbackFor = EntiteIntrouvableException.class)
    public Cotisation enregistrerCotisation(Long membreId, BigDecimal montant)
            throws EntiteIntrouvableException {

        Membre membre = membreRepository.findById(membreId)
                .orElseThrow(() -> new EntiteIntrouvableException("Membre introuvable avec l'id : " + membreId));

        if (montant == null || montant.compareTo(MONTANT_MINIMUM) < 0) {
            throw new IllegalArgumentException(
                    "Le montant de la cotisation doit être au moins de " + MONTANT_MINIMUM + " FCFA.");
        }

        LocalDate date = LocalDate.now();

        Cotisation cotisation = new Cotisation();
        cotisation.setMembre(membre);
        cotisation.setMontant(montant);
        cotisation.setDate(date);
        cotisation.setEnRetard(date.getDayOfMonth() > JOUR_LIMITE);

        return cotisationRepository.save(cotisation);
    }

    public BigDecimal getTotalCotisations(Long membreId) {
        BigDecimal total = cotisationRepository.getTotalCotisations(membreId);
        return total != null ? total : BigDecimal.ZERO;
    }

    public List<Membre> getMembresAyantCotiseAuMois(YearMonth mois) {
        LocalDate debut = mois.atDay(1);
        LocalDate fin = mois.atEndOfMonth();

        return cotisationRepository.findByDateBetween(debut, fin)
                .stream()
                .map(Cotisation::getMembre)
                .distinct()
                .collect(Collectors.toList());
    }
}