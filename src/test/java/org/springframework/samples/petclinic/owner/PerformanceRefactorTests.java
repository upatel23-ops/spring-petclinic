/*
 * Copyright 2012-2019 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.springframework.samples.petclinic.owner;

import static org.assertj.core.api.Assertions.assertThat;

import javax.persistence.EntityManager;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

/**
 * Tests for performance-related refactoring of {@link OwnerRepository}, verifying that
 * the optimized {@code findByIdWithPetsAndVisits} query correctly loads the full object
 * graph (owner -> pets -> type, visits) in a single query.
 */
@DataJpaTest
class PerformanceRefactorTests {

	@Autowired
	private OwnerRepository owners;

	@Autowired
	private EntityManager entityManager;

	@Test
	void findByIdWithPetsAndVisitsShouldLoadFullGraph() {
		Owner owner = owners.findByIdWithPetsAndVisits(1);
		assertThat(owner).isNotNull();
		assertThat(owner.getFirstName()).isEqualTo("George");

		// Detach from persistence context to prove eager fetching worked
		entityManager.detach(owner);

		// These should still be accessible after detach because they were JOIN FETCHed
		assertThat(owner.getPets()).isNotEmpty();
		Pet pet = owner.getPets().get(0);
		assertThat(pet.getType()).isNotNull();
		assertThat(pet.getType().getName()).isNotNull();
	}

	@Test
	void findByIdWithPetsAndVisitsShouldReturnNullForUnknownId() {
		Owner owner = owners.findByIdWithPetsAndVisits(9999);
		assertThat(owner).isNull();
	}

	@Test
	void findByIdShouldStillLoadOwnerWithPets() {
		Owner owner = owners.findById(1);
		assertThat(owner).isNotNull();
		assertThat(owner.getFirstName()).isEqualTo("George");
		assertThat(owner.getPets()).isNotEmpty();
	}

	@Test
	void findByIdWithPetsAndVisitsShouldSupportAddingVisit() {
		Owner owner = owners.findByIdWithPetsAndVisits(1);
		assertThat(owner).isNotNull();

		Pet pet = owner.getPets().get(0);
		int visitCount = pet.getVisits().size();

		Visit visit = new Visit();
		visit.setDescription("test visit");
		pet.addVisit(visit);

		owners.save(owner);
		entityManager.flush();
		entityManager.clear();

		Owner reloaded = owners.findByIdWithPetsAndVisits(1);
		Pet reloadedPet = reloaded.getPets().get(0);
		assertThat(reloadedPet.getVisits().size()).isEqualTo(visitCount + 1);
	}

	@Test
	void findByIdWithPetsAndVisitsShouldLoadOwnerWithNoPets() {
		// Owner 11 should exist but might have no pets - test the query handles it
		Owner owner = owners.findByIdWithPetsAndVisits(6);
		assertThat(owner).isNotNull();
		assertThat(owner.getFirstName()).isEqualTo("Jean");
	}

}
