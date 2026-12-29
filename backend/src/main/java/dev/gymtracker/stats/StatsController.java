package dev.gymtracker.stats;

import dev.gymtracker.stats.StatsResponses.ExerciseProgression;
import dev.gymtracker.stats.StatsResponses.MuscleGroupShare;
import dev.gymtracker.stats.StatsResponses.PeriodSeries;
import dev.gymtracker.stats.StatsResponses.Summary;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * F5. Todos aceitam {@code from}/{@code to} (dias, inclusive, no fuso America/Sao_Paulo; padrão:
 * últimos 90 dias) e consideram só treinos finalizados e séries que não são de aquecimento.
 */
@Tag(name = "Dashboard", description = "F5: estatísticas")
@RestController
@RequestMapping("/api/v1/stats")
class StatsController {

	private final StatsService service;

	StatsController(StatsService service) {
		this.service = service;
	}

	@Operation(summary = "Totais do período", description = "Treinos, dias com treino, séries, repetições, volume e duração média.")
	@GetMapping("/summary")
	Summary summary(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
		return service.summary(from, to);
	}

	@Operation(summary = "Treinos por semana ou mês",
			description = "Semana ISO (começa na segunda). Inclui os períodos sem treino. Traz também séries e volume.")
	@GetMapping("/frequency")
	PeriodSeries frequency(@RequestParam(defaultValue = "WEEK") String granularity,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
		return service.perPeriod(granularity, from, to);
	}

	@Operation(summary = "Volume por semana ou mês", description = "Mesma série de /frequency.")
	@GetMapping("/volume")
	PeriodSeries volume(@RequestParam(defaultValue = "WEEK") String granularity,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
		return service.perPeriod(granularity, from, to);
	}

	@Operation(summary = "Séries e volume por grupo muscular")
	@GetMapping("/muscle-groups")
	List<MuscleGroupShare> muscleGroups(
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
		return service.muscleGroups(from, to);
	}

	@Operation(summary = "Evolução de carga e 1RM",
			description = "exerciseIds (até 5) ou, sem eles, os `limit` (padrão 3) exercícios mais feitos no período.")
	@GetMapping("/progression")
	List<ExerciseProgression> progression(@RequestParam(required = false) List<UUID> exerciseIds,
			@RequestParam(required = false) Integer limit,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
		return service.progression(exerciseIds, limit, from, to);
	}

}
