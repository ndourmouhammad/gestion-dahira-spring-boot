package sn.dahira.web;

import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import sn.dahira.dto.EvenementRequest;
import sn.dahira.dto.EvenementResponse;
import sn.dahira.entity.Evenement;
import sn.dahira.exception.EntiteIntrouvableException;
import sn.dahira.exception.MembreDejaInscritException;
import sn.dahira.mapper.EvenementMapper;
import sn.dahira.repository.EvenementRepository;
import sn.dahira.service.MembreService;

import java.util.List;

@RestController
@RequestMapping("/api/evenements")
public class EvenementController {

    @Autowired
    private EvenementRepository evenementRepository;

    @Autowired
    private MembreService membreService;

    @GetMapping
    public List<EvenementResponse> liste() {
        return evenementRepository.findAll()
                .stream()
                .map(EvenementMapper::toResponse)
                .toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<EvenementResponse> detail(@PathVariable Long id) throws EntiteIntrouvableException {
        Evenement evenement = evenementRepository.findById(id)
                .orElseThrow(() -> new EntiteIntrouvableException("Événement introuvable avec l'id : " + id));
        return ResponseEntity.ok(EvenementMapper.toResponse(evenement));
    }

    @PostMapping
    public ResponseEntity<EvenementResponse> ajouter(@Valid @RequestBody EvenementRequest request) {
        Evenement evenement = EvenementMapper.toEntity(request);
        Evenement saved = evenementRepository.save(evenement);
        return ResponseEntity.status(HttpStatus.CREATED).body(EvenementMapper.toResponse(saved));
    }

    @PostMapping("/{evenementId}/inscrire/{membreId}")
    public ResponseEntity<Void> inscrire(@PathVariable Long evenementId, @PathVariable Long membreId)
            throws EntiteIntrouvableException, MembreDejaInscritException {

        membreService.inscrireMembreAEvenement(membreId, evenementId);
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> supprimer(@PathVariable Long id) throws EntiteIntrouvableException {
        if (!evenementRepository.existsById(id)) {
            throw new EntiteIntrouvableException("Événement introuvable avec l'id : " + id);
        }
        evenementRepository.deleteById(id);
        return ResponseEntity.noContent().build();
    }
}