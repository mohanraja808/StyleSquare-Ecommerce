package com.stylesquare.catalog;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name="products")
public class Product {
    @Id
    private Long id;
    private String name;
    @Column(columnDefinition="TEXT")
    private String description;
    private String specifications;
    private BigDecimal price;
    private boolean active;

    protected Product() {}

    public record Detail(long id, String name, String description, String specifications, BigDecimal price) {}

    public Detail detail() {
        return new Detail(id, name, description, specifications, price);
    }
}

