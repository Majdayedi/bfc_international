package bfc.bfc.entities;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "activity_logs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ActivityLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "user_name", nullable = false)
    private String userName;

    // CREATED, UPDATED or DELETED
    @Column(nullable = false)
    private String action;

    // article, course, team member, user, ...
    @Column
    private String section;

    // Human readable item name (title, name, email), when available.
    @Column(name = "item_label")
    private String itemLabel;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
