package com.bgdl.bgdl.models.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "community_events")
public class CommunityEvent extends BaseEntity {
    @Column(nullable = false, length = 200)
    private String titleBg;

    @Column(nullable = false, length = 200)
    private String titleEn;

    @Column(columnDefinition = "text")
    private String descriptionBg;

    @Column(columnDefinition = "text")
    private String descriptionEn;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "demon_id")
    private Demon demon;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "badge_id")
    private Badge badge;

    @Column(length = 2048)
    private String bannerImage;

    @Column(length = 255)
    private String badgeImage;

    @Column(nullable = false)
    private LocalDateTime startedAt;

    @Column
    private LocalDateTime endsAt;

    @Column(nullable = false)
    private boolean active;
}
