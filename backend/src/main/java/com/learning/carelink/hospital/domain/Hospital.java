package com.learning.carelink.hospital.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Column;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "hospitals")
@Getter
@NoArgsConstructor
public class Hospital {
    @Id
    private String id;
    private String name;
    private String place;
    private String focus;
    @Column(insertable=false,updatable=false)
    private String status;
    public Hospital(String id,String name,String place,String focus) {
        this.id=id; this.name=name; this.place=place; this.focus=focus;
    }
}
