package com.glasser.domain.ejercicio.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import com.glasser.domain.ejercicio.dto.EjerciciosPaginaResponse;
import com.glasser.domain.ejercicio.dto.GrupoMuscularResponse;
import com.glasser.domain.ejercicio.entity.Ejercicio;
import com.glasser.domain.ejercicio.entity.GrupoMuscular;
import com.glasser.domain.ejercicio.repository.EjercicioRepository;
import com.glasser.domain.ejercicio.repository.GrupoMuscularRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.BeanUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class EjercicioServiceTests {

	@Mock
	private GrupoMuscularRepository grupoMuscularRepository;
	@Mock
	private EjercicioRepository ejercicioRepository;
	@InjectMocks
	private EjercicioService service;

	private static GrupoMuscular grupo(String nombre) {
		GrupoMuscular grupo = BeanUtils.instantiateClass(GrupoMuscular.class);
		ReflectionTestUtils.setField(grupo, "id", UUID.randomUUID());
		ReflectionTestUtils.setField(grupo, "nombre", nombre);
		return grupo;
	}

	private static Ejercicio ejercicio(String nombre, GrupoMuscular grupo) {
		Ejercicio ejercicio = BeanUtils.instantiateClass(Ejercicio.class);
		ReflectionTestUtils.setField(ejercicio, "id", UUID.randomUUID());
		ReflectionTestUtils.setField(ejercicio, "nombre", nombre);
		ReflectionTestUtils.setField(ejercicio, "grupoMuscular", grupo);
		return ejercicio;
	}

	@Test
	void listarGruposMuscularesDevuelveLosGruposEnElOrdenDelRepositorio() {
		GrupoMuscular biceps = grupo("Bíceps");
		GrupoMuscular core = grupo("Core");
		when(grupoMuscularRepository.findAllByOrderByNombreAsc()).thenReturn(List.of(biceps, core));

		List<GrupoMuscularResponse> grupos = service.listarGruposMusculares();

		assertThat(grupos).extracting(GrupoMuscularResponse::nombre).containsExactly("Bíceps", "Core");
		assertThat(grupos.get(0).id()).isEqualTo(biceps.getId());
	}

	@Test
	void buscarDevuelveElGrupoDeCadaEjercicioYLosDatosDeLaPagina() {
		GrupoMuscular pecho = grupo("Pecho");
		Ejercicio press = ejercicio("Press de banca plano con barra", pecho);
		Pageable pageable = PageRequest.of(1, 5);
		when(ejercicioRepository.buscar(any(), any(), any()))
				.thenReturn(new PageImpl<>(List.of(press), pageable, 6));

		EjerciciosPaginaResponse pagina = service.buscar("press", pecho.getId(), 1, 5);

		assertThat(pagina.contenido()).hasSize(1);
		assertThat(pagina.contenido().get(0).id()).isEqualTo(press.getId());
		assertThat(pagina.contenido().get(0).nombre()).isEqualTo("Press de banca plano con barra");
		assertThat(pagina.contenido().get(0).grupoMuscular().id()).isEqualTo(pecho.getId());
		assertThat(pagina.contenido().get(0).grupoMuscular().nombre()).isEqualTo("Pecho");
		assertThat(pagina.pagina()).isEqualTo(1);
		assertThat(pagina.tamanio()).isEqualTo(5);
		assertThat(pagina.totalElementos()).isEqualTo(6);
		assertThat(pagina.totalPaginas()).isEqualTo(2);
	}

	@Test
	void buscarRecortaElTextoYLePasaAlRepositorioLosFiltrosYLaPagina() {
		UUID grupoId = UUID.randomUUID();
		when(ejercicioRepository.buscar(any(), any(), any())).thenReturn(Page.empty());

		service.buscar("  biceps  ", grupoId, 2, 10);

		ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
		verify(ejercicioRepository).buscar(eq("biceps"), eq(grupoId), pageable.capture());
		assertThat(pageable.getValue().getPageNumber()).isEqualTo(2);
		assertThat(pageable.getValue().getPageSize()).isEqualTo(10);
	}

	@Test
	void buscarSinTextoNiGrupoNoFiltraNada() {
		when(ejercicioRepository.buscar(any(), any(), any())).thenReturn(Page.empty());

		service.buscar(null, null, 0, 20);
		service.buscar("   ", null, 0, 20);

		verify(ejercicioRepository, times(2)).buscar(eq(""), eq(null), any());
	}

	@Test
	void buscarDevuelvePaginaVaciaCuandoElRepositorioNoEncuentraNada() {
		when(ejercicioRepository.buscar(any(), any(), any())).thenReturn(Page.empty());

		EjerciciosPaginaResponse pagina = service.buscar("inexistente", UUID.randomUUID(), 0, 20);

		assertThat(pagina.contenido()).isEmpty();
		assertThat(pagina.totalElementos()).isZero();
	}
}
