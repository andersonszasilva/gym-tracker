package dev.gymtracker.shared.error;

import java.net.URI;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Erros no formato RFC 9457 ({@code application/problem+json}). */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

	private static final String TYPE_BASE = "https://gymtracker.dev/problems/";

	@ExceptionHandler(NotFoundException.class)
	ProblemDetail handleNotFound(NotFoundException ex) {
		var pd = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
		pd.setType(URI.create(TYPE_BASE + "not-found"));
		return pd;
	}

	@ExceptionHandler(BusinessRuleException.class)
	ProblemDetail handleBusinessRule(BusinessRuleException ex) {
		var pd = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
		pd.setType(URI.create(TYPE_BASE + ex.code()));
		pd.setProperty("code", ex.code());
		return pd;
	}

	@ExceptionHandler(BadRequestException.class)
	ProblemDetail handleBadRequest(BadRequestException ex) {
		var pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
		pd.setType(URI.create(TYPE_BASE + "bad-request"));
		return pd;
	}

	@ExceptionHandler(FieldValidationException.class)
	ProblemDetail handleFieldValidation(FieldValidationException ex) {
		var pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Dados inválidos");
		pd.setType(URI.create(TYPE_BASE + "validation"));
		pd.setProperty("errors", Map.of(ex.field(), ex.getMessage()));
		return pd;
	}

	/** Ordenação por propriedade inexistente (ex.: ?sort=foo). */
	@ExceptionHandler(PropertyReferenceException.class)
	ProblemDetail handleBadSort(PropertyReferenceException ex) {
		var pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
				"Campo de ordenação inválido: " + ex.getPropertyName());
		pd.setType(URI.create(TYPE_BASE + "bad-request"));
		return pd;
	}

	/** Inclui os erros por campo no corpo da resposta 400. */
	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		var pd = ex.getBody();
		pd.setType(URI.create(TYPE_BASE + "validation"));
		Map<String, String> errors = ex.getBindingResult().getFieldErrors().stream()
			.collect(Collectors.toMap(fe -> fe.getField(),
					fe -> fe.getDefaultMessage() == null ? "inválido" : fe.getDefaultMessage(),
					(a, b) -> a + "; " + b));
		pd.setProperty("errors", errors);
		return handleExceptionInternal(ex, pd, headers, status, request);
	}

}
