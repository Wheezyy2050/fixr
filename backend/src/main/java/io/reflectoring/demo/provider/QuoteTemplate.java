package io.reflectoring.demo.provider;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.math.BigDecimal;

@Embeddable
public class QuoteTemplate {

    @Column(length = 120)
    private String name;

    @Column(precision = 12, scale = 2)
    private BigDecimal callOutFee;

    @Column(precision = 12, scale = 2)
    private BigDecimal labor;

    @Column(precision = 12, scale = 2)
    private BigDecimal parts;

    @Column(length = 120)
    private String eta;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public BigDecimal getCallOutFee() { return callOutFee; }
    public void setCallOutFee(BigDecimal callOutFee) { this.callOutFee = callOutFee; }
    public BigDecimal getLabor() { return labor; }
    public void setLabor(BigDecimal labor) { this.labor = labor; }
    public BigDecimal getParts() { return parts; }
    public void setParts(BigDecimal parts) { this.parts = parts; }
    public String getEta() { return eta; }
    public void setEta(String eta) { this.eta = eta; }
}
