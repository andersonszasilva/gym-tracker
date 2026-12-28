package dev.gymtracker.exercise;

public enum Equipment {

	BARRA("Barra"),
	HALTER("Halter"),
	MAQUINA("Máquina"),
	POLIA("Polia / cabo"),
	PESO_CORPORAL("Peso corporal"),
	KETTLEBELL("Kettlebell"),
	ELASTICO("Elástico"),
	SMITH("Smith"),
	OUTRO("Outro");

	private final String label;

	Equipment(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}

}
