package sn.dahira.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.dahira.entity.Evenement;
import sn.dahira.entity.Membre;
import sn.dahira.exception.EntiteIntrouvableException;
import sn.dahira.exception.MembreDejaInscritException;
import sn.dahira.repository.EvenementRepository;
import sn.dahira.repository.MembreRepository;

@Service
public class MembreService {

    @Autowired
    private MembreRepository membreRepository;

    @Autowired
    private EvenementRepository evenementRepository;

    @Transactional(rollbackFor = {EntiteIntrouvableException.class, MembreDejaInscritException.class})
    public void inscrireMembreAEvenement(Long membreId, Long evenementId)
            throws EntiteIntrouvableException, MembreDejaInscritException {

        Membre membre = membreRepository.findById(membreId)
                .orElseThrow(() -> new EntiteIntrouvableException("Membre introuvable avec l'id : " + membreId));

        Evenement evenement = evenementRepository.findById(evenementId)
                .orElseThrow(() -> new EntiteIntrouvableException("Événement introuvable avec l'id : " + evenementId));

        if (membreRepository.estInscrit(membreId, evenementId)) {
            throw new MembreDejaInscritException(
                    "Le membre " + membre.getNom() + " " + membre.getPrenom()
                            + " est déjà inscrit à cet événement.");
        }

        membre.getEvenements().add(evenement);
        membreRepository.save(membre);
    }
}