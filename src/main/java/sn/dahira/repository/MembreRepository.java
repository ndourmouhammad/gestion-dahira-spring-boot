package sn.dahira.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.dahira.entity.Membre;

public interface MembreRepository extends JpaRepository<Membre, Long> {

    @Query("SELECT COUNT(m) > 0 FROM Membre m JOIN m.evenements e WHERE m.id = :membreId AND e.id = :evenementId")
    boolean estInscrit(@Param("membreId") Long membreId, @Param("evenementId") Long evenementId);
}