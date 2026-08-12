package sn.dahira.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.dahira.entity.Cotisation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface CotisationRepository extends JpaRepository<Cotisation, Long> {

    List<Cotisation> findByMembreIdOrderByDateDesc(Long membreId);

    @Query("SELECT SUM(c.montant) FROM Cotisation c WHERE c.membre.id = :membreId")
    BigDecimal getTotalCotisations(@Param("membreId") Long membreId);

    List<Cotisation> findByDateBetween(LocalDate debut, LocalDate fin);
}