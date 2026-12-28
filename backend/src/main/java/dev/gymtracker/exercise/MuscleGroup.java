package dev.gymtracker.exercise;

public enum MuscleGroup {

	PEITO("Peito"),
	COSTAS("Costas"),
	OMBROS("Ombros"),
	BICEPS("Bíceps"),
	TRICEPS("Tríceps"),
	ANTEBRACO("Antebraço"),
	ABDOMEN("Abdômen"),
	QUADRICEPS("Quadríceps"),
	POSTERIORES("Posteriores de coxa"),
	GLUTEOS("Glúteos"),
	PANTURRILHAS("Panturrilhas"),
	CORPO_INTEIRO("Corpo inteiro"),
	CARDIO("Cardio");

	private final String label;

	MuscleGroup(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}

}
