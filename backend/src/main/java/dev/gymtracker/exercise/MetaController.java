package dev.gymtracker.exercise;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Arrays;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Metadados", description = "Valores válidos dos enums, com rótulos para exibição")
@RestController
@RequestMapping("/api/v1/meta")
class MetaController {

	record Option(String code, String label) {
	}

	@Operation(summary = "Grupos musculares")
	@GetMapping("/muscle-groups")
	List<Option> muscleGroups() {
		return Arrays.stream(MuscleGroup.values()).map(m -> new Option(m.name(), m.label())).toList();
	}

	@Operation(summary = "Equipamentos")
	@GetMapping("/equipment")
	List<Option> equipment() {
		return Arrays.stream(Equipment.values()).map(e -> new Option(e.name(), e.label())).toList();
	}

}
