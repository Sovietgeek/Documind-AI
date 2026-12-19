package com.documind.vector;

import com.documind.config.EmbeddingProperties;
import com.documind.config.QdrantProperties;
import com.google.common.util.concurrent.Futures;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.qdrant.client.QdrantClient;
import io.qdrant.client.grpc.Collections.CollectionConfig;
import io.qdrant.client.grpc.Collections.CollectionInfo;
import io.qdrant.client.grpc.Collections.CollectionOperationResponse;
import io.qdrant.client.grpc.Collections.CollectionParams;
import io.qdrant.client.grpc.Collections.Distance;
import io.qdrant.client.grpc.Collections.PayloadSchemaInfo;
import io.qdrant.client.grpc.Collections.PayloadSchemaType;
import io.qdrant.client.grpc.Collections.VectorParams;
import io.qdrant.client.grpc.Collections.VectorParamsMap;
import io.qdrant.client.grpc.Collections.VectorsConfig;
import io.qdrant.client.grpc.Points.UpdateResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class QdrantCollectionManagerTest {

	private static final String COLLECTION = "documind_chunks_test_v1";
	private static final int DIMENSIONS = 1_536;

	@Mock
	private QdrantClient qdrantClient;

	private EmbeddingProperties embeddingProperties;

	@BeforeEach
	void setUp() {
		embeddingProperties = new EmbeddingProperties(
				"local", "documind-local-hash-v1", DIMENSIONS, 16, COLLECTION, "COSINE");
	}

	@Test
	void createsMissingCollectionWithConfiguredSizeAndCosineDistance() {
		given(qdrantClient.collectionExistsAsync(eq(COLLECTION), any(Duration.class)))
				.willReturn(Futures.immediateFuture(false));
		given(qdrantClient.createCollectionAsync(eq(COLLECTION), any(VectorParams.class),
				any(Duration.class)))
				.willReturn(Futures.immediateFuture(CollectionOperationResponse.getDefaultInstance()));

		QdrantCollectionManager manager = manager(true, false);
		manager.initialize();

		ArgumentCaptor<VectorParams> params = ArgumentCaptor.forClass(VectorParams.class);
		then(qdrantClient).should().createCollectionAsync(eq(COLLECTION), params.capture(),
				any(Duration.class));
		assertThat(params.getValue().getSize()).isEqualTo(DIMENSIONS);
		assertThat(params.getValue().getDistance()).isEqualTo(Distance.Cosine);
		assertThat(manager.isReady()).isTrue();
		assertThat(manager.collectionName()).isEqualTo(COLLECTION);
		assertThat(manager.dimensions()).isEqualTo(DIMENSIONS);
	}

	@Test
	void reusesACompatibleExistingCollectionWithoutRecreatingIt() {
		given(qdrantClient.collectionExistsAsync(eq(COLLECTION), any(Duration.class)))
				.willReturn(Futures.immediateFuture(true));
		given(qdrantClient.getCollectionInfoAsync(eq(COLLECTION), any(Duration.class)))
				.willReturn(Futures.immediateFuture(info(DIMENSIONS, Distance.Cosine)));

		QdrantCollectionManager manager = manager(true, false);
		manager.initialize();

		assertThat(manager.isReady()).isTrue();
		then(qdrantClient).should(never()).createCollectionAsync(anyString(),
				any(VectorParams.class), any(Duration.class));
	}

	@Test
	void rejectsACollectionWithADifferentVectorSize() {
		given(qdrantClient.collectionExistsAsync(eq(COLLECTION), any(Duration.class)))
				.willReturn(Futures.immediateFuture(true));
		given(qdrantClient.getCollectionInfoAsync(eq(COLLECTION), any(Duration.class)))
				.willReturn(Futures.immediateFuture(info(768, Distance.Cosine)));

		QdrantCollectionManager manager = manager(true, false);

		assertThatThrownBy(manager::initialize)
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("has vector size 768")
				.hasMessageContaining("documind.embedding.dimensions=1536")
				.hasMessageContaining("cannot be resized in place");
		assertThat(manager.isReady()).isFalse();
	}

	@Test
	void rejectsACollectionWithANonCosineDistance() {
		given(qdrantClient.collectionExistsAsync(eq(COLLECTION), any(Duration.class)))
				.willReturn(Futures.immediateFuture(true));
		given(qdrantClient.getCollectionInfoAsync(eq(COLLECTION), any(Duration.class)))
				.willReturn(Futures.immediateFuture(info(DIMENSIONS, Distance.Dot)));

		QdrantCollectionManager manager = manager(true, false);

		assertThatThrownBy(manager::initialize)
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("uses distance Dot")
				.hasMessageContaining("requires COSINE");
	}

	@Test
	void rejectsACollectionThatUsesNamedVectors() {
		VectorParamsMap namedVectors = VectorParamsMap.newBuilder()
				.putMap("default", VectorParams.newBuilder()
						.setSize(DIMENSIONS)
						.setDistance(Distance.Cosine)
						.build())
				.build();
		CollectionInfo named = infoWithVectors(
				VectorsConfig.newBuilder().setParamsMap(namedVectors).build());

		given(qdrantClient.collectionExistsAsync(eq(COLLECTION), any(Duration.class)))
				.willReturn(Futures.immediateFuture(true));
		given(qdrantClient.getCollectionInfoAsync(eq(COLLECTION), any(Duration.class)))
				.willReturn(Futures.immediateFuture(named));

		QdrantCollectionManager manager = manager(true, false);

		assertThatThrownBy(manager::initialize)
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("uses named vectors")
				.hasMessageContaining("single unnamed vector");
	}

	@Test
	void failsClearlyWhenTheCollectionIsMissingAndInitializationIsDisabled() {
		given(qdrantClient.collectionExistsAsync(eq(COLLECTION), any(Duration.class)))
				.willReturn(Futures.immediateFuture(false));

		QdrantCollectionManager manager = manager(false, false);

		assertThatThrownBy(manager::initialize)
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("does not exist")
				.hasMessageContaining("initialize-schema=false");
		then(qdrantClient).should(never()).createCollectionAsync(anyString(),
				any(VectorParams.class), any(Duration.class));
	}

	@Test
	void wrapsQdrantConnectionFailuresWithAStartupHint() {
		given(qdrantClient.collectionExistsAsync(eq(COLLECTION), any(Duration.class)))
				.willReturn(Futures.immediateFailedFuture(
						new StatusRuntimeException(Status.UNAVAILABLE)));

		QdrantCollectionManager manager = manager(true, false);

		assertThatThrownBy(manager::initialize)
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("Could not initialize Qdrant collection")
				.hasMessageContaining("docker compose up -d qdrant")
				.hasRootCauseInstanceOf(StatusRuntimeException.class);
	}

	@Test
	void createsOnlyTheMissingPayloadIndexes() {
		CollectionInfo existing = info(DIMENSIONS, Distance.Cosine).toBuilder()
				.putPayloadSchema("userId", PayloadSchemaInfo.newBuilder()
						.setDataType(PayloadSchemaType.Integer)
						.build())
				.build();
		given(qdrantClient.collectionExistsAsync(eq(COLLECTION), any(Duration.class)))
				.willReturn(Futures.immediateFuture(true));
		given(qdrantClient.getCollectionInfoAsync(eq(COLLECTION), any(Duration.class)))
				.willReturn(Futures.immediateFuture(existing));
		given(qdrantClient.createPayloadIndexAsync(anyString(), anyString(), any(),
				any(), anyBoolean(), any(), any(Duration.class)))
				.willReturn(Futures.immediateFuture(UpdateResult.getDefaultInstance()));

		QdrantCollectionManager manager = manager(true, true);
		manager.initialize();

		then(qdrantClient).should(never()).createPayloadIndexAsync(eq(COLLECTION), eq("userId"),
				any(), any(), anyBoolean(), any(), any(Duration.class));
		then(qdrantClient).should().createPayloadIndexAsync(eq(COLLECTION), eq("documentId"),
				eq(PayloadSchemaType.Keyword), isNull(), eq(true), isNull(), any(Duration.class));
		then(qdrantClient).should().createPayloadIndexAsync(eq(COLLECTION), eq("embeddingSpace"),
				eq(PayloadSchemaType.Keyword), isNull(), eq(true), isNull(), any(Duration.class));
	}

	private QdrantCollectionManager manager(boolean initializeSchema, boolean createPayloadIndexes) {
		QdrantProperties qdrantProperties = new QdrantProperties(
				"localhost", 6334, false, null, 5, 64, initializeSchema, createPayloadIndexes);
		return new QdrantCollectionManager(qdrantClient, embeddingProperties, qdrantProperties);
	}

	private CollectionInfo info(int size, Distance distance) {
		return infoWithVectors(VectorsConfig.newBuilder()
				.setParams(VectorParams.newBuilder().setSize(size).setDistance(distance))
				.build());
	}

	private CollectionInfo infoWithVectors(VectorsConfig vectorsConfig) {
		return CollectionInfo.newBuilder()
				.setConfig(CollectionConfig.newBuilder()
						.setParams(CollectionParams.newBuilder()
								.setVectorsConfig(vectorsConfig)))
				.build();
	}
}
