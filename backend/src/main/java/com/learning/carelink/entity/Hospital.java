package com.learning.carelink.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "hospitals")
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class Hospital {
    @Id
    private String id;
    private String name;
    private String place;
    private String focus;
}
