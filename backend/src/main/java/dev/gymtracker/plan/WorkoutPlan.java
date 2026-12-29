package dev.gymtracker.plan;

import dev.gymtracker.exercise.Exercise;
import dev.gymtracker.shared.error.BadRequestException;
import dev.gymtracker.shared.error.NotFoundException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** Ficha de treino (F2): agregado que controla seus itens e as posições deles. */
@Entity
@Table(name = "workout_plan")
public class WorkoutPlan {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(name = "user_id", nullable = false, updatable = false)
	private UUID userId;

	@Column(nullable = false, length = 60)
	private String name;

	private String description;

	@Column(name = "display_order", nullable = false)
	private int displayOrder;

	@Column(nullable = false)
	private boolean active = true;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@OneToMany(mappedBy = "plan", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("position")
	private List<PlanItem> items = new ArrayList<>();

	protected WorkoutPlan() {
		// JPA
	}

	WorkoutPlan(UUID userId, String name, String description, int displayOrder, Instant now) {
		this.userId = userId;
		this.name = name;
		this.description = description;
		this.displayOrder = displayOrder;
		this.createdAt = now;
		this.updatedAt = now;
	}

	void update(String name, String description, Integer displayOrder, Instant now) {
		this.name = name;
		this.description = description;
		if (displayOrder != null) {
			this.displayOrder = displayOrder;
		}
		this.updatedAt = now;
	}

	void setActive(boolean active, Instant now) {
		this.active = active;
		this.updatedAt = now;
	}

	/** Adiciona ao final da ficha. */
	PlanItem addItem(Exercise exercise, PlanItem.Params params, Instant now) {
		var item = new PlanItem(this, exercise, items.size() + 1, params);
		items.add(item);
		this.updatedAt = now;
		return item;
	}

	PlanItem item(UUID itemId) {
		return items.stream()
			.filter(i -> i.getId().equals(itemId))
			.findFirst()
			.orElseThrow(() -> new NotFoundException("Item da ficha", itemId));
	}

	void updateItem(UUID itemId, PlanItem.Params params, Instant now) {
		item(itemId).update(params);
		this.updatedAt = now;
	}

	/** Remove e renumera os demais, sem buracos nas posições. */
	void removeItem(UUID itemId, Instant now) {
		items.remove(item(itemId));
		renumber();
		this.updatedAt = now;
	}

	/** F2.4: aplica a nova ordem completa; {@code itemIds} deve conter exatamente os itens da ficha. */
	void reorder(List<UUID> itemIds, Instant now) {
		var current = items.stream().map(PlanItem::getId).sorted().toList();
		if (itemIds.size() != items.size() || !itemIds.stream().sorted().toList().equals(current)) {
			throw new BadRequestException("A nova ordem deve conter exatamente os itens da ficha, sem repetir");
		}
		items.sort((a, b) -> Integer.compare(itemIds.indexOf(a.getId()), itemIds.indexOf(b.getId())));
		renumber();
		this.updatedAt = now;
	}

	private void renumber() {
		for (int i = 0; i < items.size(); i++) {
			items.get(i).setPosition(i + 1);
		}
	}

	public UUID getId() {
		return id;
	}

	public UUID getUserId() {
		return userId;
	}

	public String getName() {
		return name;
	}

	public String getDescription() {
		return description;
	}

	public int getDisplayOrder() {
		return displayOrder;
	}

	public boolean isActive() {
		return active;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

	/** Itens na ordem da ficha (somente leitura). */
	public List<PlanItem> getItems() {
		return Collections.unmodifiableList(items);
	}

}
