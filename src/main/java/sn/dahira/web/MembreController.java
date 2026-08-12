package sn.dahira.web;

import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import sn.dahira.dto.MembreRequest;
import sn.dahira.dto.MembreResponse;
import sn.dahira.entity.Membre;
import sn.dahira.exception.EntiteIntrouvableException;
import sn.dahira.mapper.MembreMapper;
import sn.dahira.repository.MembreRepository;
import sn.dahira.service.CotisationService;

import java.time.YearMonth;
import java.util.List;

@RestController
@RequestMapping("/api/membres")
public class MembreController {

    @Autowired
    private MembreRepository membreRepository;

    @Autowired
    private CotisationService cotisationService;

    @GetMapping
    public List<MembreResponse> liste() {
        return membreRepository.findAll()
                .stream()
                .map(MembreMapper::toResponse)
                .toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<MembreResponse> detail(@PathVariable Long id) throws EntiteIntrouvableException {
        Membre membre = membreRepository.findById(id)
                .orElseThrow(() -> new EntiteIntrouvableException("Membre introuvable avec l'id : " + id));
        return ResponseEntity.ok(MembreMapper.toResponse(membre));
    }

    @PostMapping
    public ResponseEntity<MembreResponse> creer(@Valid @RequestBody MembreRequest request) {
        Membre membre = MembreMapper.toEntity(request);
        Membre saved = membreRepository.save(membre);
        return ResponseEntity.status(HttpStatus.CREATED).body(MembreMapper.toResponse(saved));
    }

    @PutMapping("/{id}")
    public ResponseEntity<MembreResponse> modifier(@PathVariable Long id,
                                                   @Valid @RequestBody MembreRequest request)
            throws EntiteIntrouvableException {

        Membre membre = membreRepository.findById(id)
                .orElseThrow(() -> new EntiteIntrouvableException("Membre introuvable avec l'id : " + id));

        MembreMapper.updateEntity(membre, request);
        Membre updated = membreRepository.save(membre);
        return ResponseEntity.ok(MembreMapper.toResponse(updated));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> supprimer(@PathVariable Long id) throws EntiteIntrouvableException {
        if (!membreRepository.existsById(id)) {
            throw new EntiteIntrouvableException("Membre introuvable avec l'id : " + id);
        }
        membreRepository.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/cotisants")
    public List<MembreResponse> membresCotisants(@RequestParam YearMonth mois) {
        return cotisationService.getMembresAyantCotiseAuMois(mois)
                .stream()
                .map(MembreMapper::toResponse)
                .toList();
    }
}