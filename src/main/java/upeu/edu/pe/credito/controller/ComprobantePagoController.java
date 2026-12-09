
package upeu.edu.pe.credito.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.transaction.annotation.Transactional;

import upeu.edu.pe.credito.entity.*;
import upeu.edu.pe.credito.repository.*;
import upeu.edu.pe.credito.service.CreditoService;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Controller
public class ComprobantePagoController {

    private final PagoRepository pagoRepository;
    private final UsuarioRepository usuarioRepository;
    private final FirmaPrestamistaRepository firmaRepository;
    private final CreditoService creditoService;

    public ComprobantePagoController(
            PagoRepository pagoRepository,
            UsuarioRepository usuarioRepository,
            FirmaPrestamistaRepository firmaRepository,
            CreditoService creditoService
    ) {
        this.pagoRepository = pagoRepository;
        this.usuarioRepository = usuarioRepository;
        this.firmaRepository = firmaRepository;
        this.creditoService = creditoService;
    }


    // =====================================================
    // VISUALIZAR COMPROBANTE
    // =====================================================

    @GetMapping("/creditos/pagos/{id}/comprobante-pago")
    @PreAuthorize("isAuthenticated()")
    @Transactional(readOnly = true)
    public String visualizarComprobante(
            @PathVariable Long id,
            java.security.Principal principal,
            Model model
    ) {

        Pago pago = creditoService.obtenerPago(id);

        if (pago.getEstado() != EstadoPago.APROBADO) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "El comprobante todavía no está disponible."
            );
        }

        Usuario usuario = usuarioRepository
                .findByDni(principal.getName())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED
                ));

        Credito credito = pago.getCuota().getCredito();

        if (!usuario.getId().equals(credito.getUsuario().getId())
                && usuario.getRol() != Rol.ADMIN) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "No tiene autorización para visualizar este comprobante."
            );

        }

        // Total contractual de todas las cuotas.
        BigDecimal totalCredito = credito.getCuotas()
                .stream()
                .map(CuotaCredito::getMontoCuota)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        totalCredito = totalCredito.setScale(
                2,
                java.math.RoundingMode.HALF_UP
        );

        // Pagos aprobados de todo el crédito.
        List<Pago> pagosAprobados =
                pagoRepository.findByCuota_Credito_IdAndEstado(
                        credito.getId(),
                        EstadoPago.APROBADO
                );

        BigDecimal totalPagado = pagosAprobados.stream()
                .map(Pago::getMonto)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        totalPagado = totalPagado.setScale(
                2,
                java.math.RoundingMode.HALF_UP
        );

        BigDecimal saldo = totalCredito
                .subtract(totalPagado)
                .max(BigDecimal.ZERO)
                .setScale(2, java.math.RoundingMode.HALF_UP);

        boolean tieneFirma = firmaRepository.existsById(1L);

        // Datos para el comprobante.
        model.addAttribute("pago", pago);
        model.addAttribute("credito", credito);
        model.addAttribute("cuota", pago.getCuota());

        model.addAttribute("totalCredito", totalCredito);
        model.addAttribute("totalPagado", totalPagado);
        model.addAttribute("saldo", saldo);

        model.addAttribute("tieneFirma", tieneFirma);

        model.addAttribute(
                "fechaComprobante",
                pago.getFechaRevision() != null
                        ? pago.getFechaRevision()
                        : pago.getFechaPago()
        );

        model.addAttribute(
                "modalidadTexto",
                switch (credito.getModalidad()) {
                    case SEMANAL_COMPUESTO -> "SEMANAL";
                    case QUINCENAL_SIMPLE -> "QUINCENAL";
                    case MENSUAL_SIMPLE -> "MENSUAL";
                    case YAPE_PROMOCIONAL -> "PROMOCIONAL";
                }
        );

        model.addAttribute(
                "metodoTexto",
                switch (pago.getMetodo()) {
                    case TRANSFERENCIA -> "TRANSFERENCIA";
                    case YAPE -> "YAPE";
                    case PLIN -> "PLIN";
                    case EFECTIVO -> "EFECTIVO";
                    case GARANTIA -> "GARANTÍA";
                }
        );

        return "creditos/comprobante-pago";
    }


    // =====================================================
    // CONFIGURAR FIRMA DEL PRESTAMISTA
    // =====================================================

    @GetMapping("/admin/comprobantes/firma")
    @PreAuthorize("hasRole('ADMIN')")
    public String administrarFirma(Model model) {

        model.addAttribute(
                "tieneFirma",
                firmaRepository.existsById(1L)
        );

        return "admin/comprobante-firma";
    }


    @PostMapping(
            value = "/admin/comprobantes/firma",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    @PreAuthorize("hasRole('ADMIN')")
    public String guardarFirma(
            @RequestParam MultipartFile firma,
            RedirectAttributes ra
    ) {

        try {

            if (firma == null || firma.isEmpty()) {
                throw new IllegalArgumentException(
                        "Seleccione una imagen de firma."
                );
            }

            if (firma.getSize() > 2 * 1024 * 1024) {
                throw new IllegalArgumentException(
                        "La firma no puede superar los 2 MB."
                );
            }

            String contentType = firma.getContentType();

            if (contentType == null ||
                    !List.of(
                            "image/png",
                            "image/jpeg",
                            "image/webp"
                    ).contains(contentType)) {

                throw new IllegalArgumentException(
                        "La firma debe ser PNG, JPG o WEBP."
                );

            }

            FirmaPrestamista configuracion =
                    firmaRepository.findById(1L)
                            .orElseGet(() -> {
                                FirmaPrestamista nueva =
                                        new FirmaPrestamista();
                                nueva.setId(1L);
                                return nueva;
                            });

            configuracion.setImagen(firma.getBytes());
            configuracion.setContentType(contentType);
            configuracion.setFechaActualizacion(
                    LocalDateTime.now()
            );

            firmaRepository.save(configuracion);

            ra.addFlashAttribute(
                    "mensajeExito",
                    "La firma del prestamista se guardó correctamente."
            );

        } catch (IOException | IllegalArgumentException e) {

            ra.addFlashAttribute(
                    "mensajeError",
                    e.getMessage()
            );

        }

        return "redirect:/admin/comprobantes/firma";
    }


    // =====================================================
    // MOSTRAR FIRMA
    // =====================================================

    @GetMapping("/comprobantes/firma")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<byte[]> mostrarFirma() {

        FirmaPrestamista firma =
                firmaRepository.findById(1L)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND
                        ));

        return ResponseEntity.ok()
                .contentType(
                        MediaType.parseMediaType(
                                firma.getContentType()
                        )
                )
                .cacheControl(CacheControl.noCache())
                .body(firma.getImagen());
    }

}
