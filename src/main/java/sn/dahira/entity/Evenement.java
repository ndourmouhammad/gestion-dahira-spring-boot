package sn.dahira.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "evenement")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Evenement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String titre;

    @Column(nullable = false)
    private LocalDate date;

    @Column(length = 150)
    private String lieu;

    // Côté inverse de la relation ManyToMany (Membre est propriétaire)
    @ManyToMany(mappedBy = "evenements")
    private List<Membre> membres = new ArrayList<>();
}