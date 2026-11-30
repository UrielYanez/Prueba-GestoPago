package com.proyecto.servicios.entity.postgres;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.time.ZoneId;

@Entity
@Table(
        name = "carrito_items",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_carrito_usuario_producto",
                columnNames = {"usuario_id", "id_producto"}
        )
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CarritoItem {

    private static final ZoneId ZONA_MX = ZoneId.of("America/Mexico_City");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @Column(name = "id_producto", nullable = false, length = 50)
    private String idProducto;

    @Column(name = "cantidad", nullable = false)
    @Builder.Default
    private Integer cantidad = 1;

    @Column(name = "seleccionado", nullable = false)
    @Builder.Default
    private Boolean seleccionado = true;

    @Column(name = "monto_variable", length = 30)
    private String montoVariable;

    @Column(name = "fecha_creacion", nullable = false)
    private LocalDateTime fechaCreacion;

    @Column(name = "fecha_actualizacion", nullable = false)
    private LocalDateTime fechaActualizacion;

    @PrePersist
    protected void onCreate() {
        LocalDateTime ahora = LocalDateTime.now(ZONA_MX);
        if (fechaCreacion == null) {
            fechaCreacion = ahora;
        }
        fechaActualizacion = ahora;
        if (cantidad == null || cantidad < 1) {
            cantidad = 1;
        }
        if (seleccionado == null) {
            seleccionado = true;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        fechaActualizacion = LocalDateTime.now(ZONA_MX);
    }
}
