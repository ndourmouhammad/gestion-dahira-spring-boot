package sn.dahira.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import sn.dahira.entity.Evenement;

public interface EvenementRepository extends JpaRepository<Evenement, Long> {
}