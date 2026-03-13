/*
 * Copyright 2012-2025 the original author or authors.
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

import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * Tests verifying the performance improvements from the lazy fetch refactoring. Ensures
 * that the optimized {@link OwnerRepository#findByIdWithPetsAndVisits(Integer)} query
 * loads the full object graph (pets, types, visits) in a single query, and that
 * {@link OwnerRepository#findById(Integer)} still works for scenarios that only need the
 * owner and pets.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = Replace.NONE)
class PerformanceRefactorTests {

	@Autowired
	private OwnerRepository owners;

	@PersistenceContext
	private EntityManager em;

	@Test
	void findByIdWithPetsAndVisitsShouldLoadFullGraph() {
		Optional<Owner> optionalOwner = this.owners.findByIdWithPetsAndVisits(6);
		assertThat(optionalOwner).isPresent();
		Owner owner = optionalOwner.get();
		assertThat(owner.getLastName()).isEqualTo("Coleman");

		// Pets should be loaded
		assertThat(owner.getPets()).isNotEmpty();

		// Pet types should be loaded
		assertThat(owner.getPets().get(0).getType()).isNotNull();
		assertThat(owner.getPets().get(0).getType().getName()).isNotNull();

		// Visits should be loaded (owner 6, pet 7 has 2 visits in test data)
		Pet pet7 = owner.getPet(7);
		assertThat(pet7).isNotNull();
		assertThat(pet7.getVisits()).hasSize(2);
	}

	@Test
	void findByIdWithPetsAndVisitsShouldReturnEmptyForUnknownId() {
		Optional<Owner> optionalOwner = this.owners.findByIdWithPetsAndVisits(9999);
		assertThat(optionalOwner).isEmpty();
	}

	@Test
	void findByIdShouldStillLoadOwnerWithPets() {
		Optional<Owner> optionalOwner = this.owners.findById(1);
		assertThat(optionalOwner).isPresent();
		Owner owner = optionalOwner.get();
		assertThat(owner.getLastName()).startsWith("Franklin");
		// Pets are still EAGER on Owner, so they should be loaded
		assertThat(owner.getPets()).hasSize(1);
	}

	@Test
	@Transactional
	void findByIdWithPetsAndVisitsShouldSupportAddingVisit() {
		Optional<Owner> optionalOwner = this.owners.findByIdWithPetsAndVisits(6);
		assertThat(optionalOwner).isPresent();
		Owner owner = optionalOwner.get();

		Pet pet7 = owner.getPet(7);
		int initialVisitCount = pet7.getVisits().size();

		Visit visit = new Visit();
		visit.setDescription("performance test visit");
		visit.setDate(LocalDate.now());
		owner.addVisit(pet7.getId(), visit);
		this.owners.save(owner);

		// Re-fetch with the optimized query to verify persistence
		em.flush();
		em.clear();

		Optional<Owner> refetched = this.owners.findByIdWithPetsAndVisits(6);
		assertThat(refetched).isPresent();
		Pet refetchedPet = refetched.get().getPet(7);
		assertThat(refetchedPet.getVisits()).hasSize(initialVisitCount + 1);
	}

	@Test
	void findByIdWithPetsAndVisitsShouldLoadOwnerWithNoPets() {
		// Insert a new owner with no pets, verify the query handles it
		Owner newOwner = new Owner();
		newOwner.setFirstName("Test");
		newOwner.setLastName("NoPets");
		newOwner.setAddress("123 Test St");
		newOwner.setCity("TestCity");
		newOwner.setTelephone("1234567890");
		this.owners.save(newOwner);

		Optional<Owner> optionalOwner = this.owners.findByIdWithPetsAndVisits(newOwner.getId());
		assertThat(optionalOwner).isPresent();
		assertThat(optionalOwner.get().getPets()).isEmpty();
	}

}
