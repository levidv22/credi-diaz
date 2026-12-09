
package upeu.edu.pe.credito.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "firma_prestamista")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class FirmaPrestamista {

    @Id
    private Long id;

    @Lob
    @Basic(fetch = FetchType.LAZY)
    @Column(name = "imagen", columnDefinition = "LONGBLOB")
    private byte[] imagen;

    @Column(name = "content_type", length = 50)
    private String contentType;

    private LocalDateTime fechaActualizacion;
}
