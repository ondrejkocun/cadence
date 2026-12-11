package sk.uniza.fri.cadence.spolocne;

import java.util.List;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/** Jednotný formát chýb pre webového klienta: {"chyba": "...", "detaily": [...]}. */
@RestControllerAdvice
public class ChybovyHandler {

    @ExceptionHandler(NenajdeneException.class)
    ResponseEntity<Map<String, Object>> nenajdene(NenajdeneException e) {
        return odpoved(HttpStatus.NOT_FOUND, e.getMessage(), List.of());
    }

    @ExceptionHandler(NeplatnaPoziadavkaException.class)
    ResponseEntity<Map<String, Object>> neplatna(NeplatnaPoziadavkaException e) {
        return odpoved(HttpStatus.UNPROCESSABLE_ENTITY, e.getMessage(), e.getDetaily());
    }

    @ExceptionHandler(PrilisVelaPokusovException.class)
    ResponseEntity<Map<String, Object>> prilisVela(PrilisVelaPokusovException e) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).header("Retry-After", String.valueOf(e.getMinut() * 60))
            .body(Map.of("chyba", e.getMessage(), "detaily", List.of()));
    }

    @ExceptionHandler(KonfliktException.class)
    ResponseEntity<Map<String, Object>> konflikt(KonfliktException e) {
        return odpoved(HttpStatus.CONFLICT, e.getMessage(), List.of());
    }

    @ExceptionHandler(ExternaPlatformaException.class)
    ResponseEntity<Map<String, Object>> platforma(ExternaPlatformaException e) {
        return odpoved(HttpStatus.BAD_GATEWAY, e.getMessage(), List.of());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Map<String, Object>> validacia(MethodArgumentNotValidException e) {
        List<String> detaily = e.getBindingResult().getFieldErrors().stream()
            .map(f -> f.getField() + ": " + f.getDefaultMessage())
            .toList();
        return odpoved(HttpStatus.BAD_REQUEST, "Neplatné údaje formulára.", detaily);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Map<String, Object>> integrita(DataIntegrityViolationException e) {
        return odpoved(HttpStatus.CONFLICT, "Údaje porušujú integritné obmedzenie databázy.", List.of());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<Map<String, Object>> velkySubor(MaxUploadSizeExceededException e) {
        return odpoved(HttpStatus.PAYLOAD_TOO_LARGE, "Súbor je príliš veľký (max. 25 MB).", List.of());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Map<String, Object>> argument(IllegalArgumentException e) {
        return odpoved(HttpStatus.BAD_REQUEST, e.getMessage(), List.of());
    }

    private static ResponseEntity<Map<String, Object>> odpoved(HttpStatus status, String sprava, List<String> detaily) {
        return ResponseEntity.status(status).body(Map.of("chyba", sprava == null ? "Chyba" : sprava, "detaily", detaily));
    }
}
