package com.bgdl.bgdl.models.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "guidelines")
public class Guidelines extends BaseEntity {
    @Column(nullable = false, columnDefinition = "text")
    private String markdownBg;

    @Column(nullable = false, columnDefinition = "text")
    private String markdownEn;
}
