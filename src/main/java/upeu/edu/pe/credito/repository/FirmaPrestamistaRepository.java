
package upeu.edu.pe.credito.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import upeu.edu.pe.credito.entity.FirmaPrestamista;

public interface FirmaPrestamistaRepository
        extends JpaRepository<FirmaPrestamista, Long> {
}
