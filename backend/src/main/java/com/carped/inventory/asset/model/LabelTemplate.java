package com.carped.inventory.asset.model;

import jakarta.persistence.*;
import lombok.Getter;
import java.math.BigDecimal;

@Entity @Table(name = "label_template") @Getter
public class LabelTemplate {
    @Id private Long id;
    private String name;
    @Column(name = "page_width_mm") private BigDecimal pageWidthMm;
    @Column(name = "page_height_mm") private BigDecimal pageHeightMm;
    private int columns;
    @Column(name = "\"rows\"") private int rows;
    @Column(name = "label_width_mm") private BigDecimal labelWidthMm;
    @Column(name = "label_height_mm") private BigDecimal labelHeightMm;
    @Column(name = "margin_top_mm") private BigDecimal marginTopMm;
    @Column(name = "margin_left_mm") private BigDecimal marginLeftMm;
    @Column(name = "gap_x_mm") private BigDecimal gapXMm;
    @Column(name = "gap_y_mm") private BigDecimal gapYMm;
    private boolean active;
}
