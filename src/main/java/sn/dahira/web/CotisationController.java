package sn.dahira.web;

import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import sn.dahira.dto.CotisationRequest;
import sn.dahira.dto.CotisationResponse;
import sn.dahira.entity.Cotisation;
import sn.dahira.exception.EntiteIntrouvableException;
import sn.dahira.mapper.CotisationMapper;
import sn.dahira.repository.CotisationRepository;
import sn.dahira.service.CotisationService;

import java.util.List;

@RestController
@RequestMapping("/api/cotisations")
public class CotisationController {

    @Autowired
    private CotisationService cotisationService;

    @Autowired
    private CotisationRepository cotisationRepository;

    @GetMapping
    public List<CotisationResponse> liste() {
        return cotisationRepository.findAll()
                .stream()
                .map(CotisationMapper::toResponse)
                .toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<CotisationResponse> detail(@PathVariable Long id) throws EntiteIntrouvableException {
        Cotisation cotisation = cotisationRepository.findById(id)
                .orElseThrow(() -> new EntiteIntrouvableException("Cotisation introuvable avec l'id : " + id));
        return ResponseEntity.ok(CotisationMapper.toResponse(cotisation));
    }

    @PostMapping
    public ResponseEntity<CotisationResponse> ajouter(@Valid @RequestBody CotisationRequest request)
            throws EntiteIntrouvableException {

        Cotisation cotisation = cotisationService.enregistrerCotisation(request.getMembreId(), request.getMontant());
        return ResponseEntity.status(HttpStatus.CREATED).body(CotisationMapper.toResponse(cotisation));
    }

    @GetMapping("/membre/{membreId}")
    public List<CotisationResponse> parMembre(@PathVariable Long membreId) {
        return cotisationRepository.findByMembreIdOrderByDateDesc(membreId)
                .stream()
                .map(CotisationMapper::toResponse)
                .toList();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> supprimer(@PathVariable Long id) throws EntiteIntrouvableException {
        if (!cotisationRepository.existsById(id)) {
            throw new EntiteIntrouvableException("Cotisation introuvable avec l'id : " + id);
        }
        cotisationRepository.deleteById(id);
        return ResponseEntity.noContent().build();
    }
}