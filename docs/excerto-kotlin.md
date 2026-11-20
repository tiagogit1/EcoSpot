# Excerto equivalente em Kotlin

O enunciado pede pelo menos um excerto na outra linguagem. A app está em Java;
abaixo está o mesmo pedido de rede (ecopontos via Overpass) nas duas versões.

## Java: Retrofit + ExecutorService + LiveData

Em Java não há coroutines. A chamada síncrona `execute()` corre numa thread de
fundo gerida por um `ExecutorService` e o resultado é publicado com `postValue`.
(Ver `MapViewModel.java` e `EcopontoRepository.java`.)

```java
public interface OverpassApi {
    @FormUrlEncoded
    @POST("api/interpreter")
    Call<OverpassResponse> procurar(@Field("data") String query);
}

public class MapViewModel extends AndroidViewModel {
    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    public final MutableLiveData<List<Ecoponto>> ecopontos = new MutableLiveData<>();
    public final MutableLiveData<Boolean> aCarregar = new MutableLiveData<>(false);
    public final MutableLiveData<String> mensagem = new MutableLiveData<>();

    public void carregar(double lat, double lon) {
        aCarregar.setValue(true);
        executor.execute(() -> {                       // thread de fundo
            try {
                ecopontos.postValue(repo.atualizar(lat, lon));
            } catch (IOException e) {
                mensagem.postValue("Sem ligação");
            } finally {
                aCarregar.postValue(false);
            }
        });
    }

    @Override
    protected void onCleared() {
        executor.shutdownNow();                        // cancelamento manual
    }
}
```

## Kotlin: Retrofit + coroutines + StateFlow

Em Kotlin a função da API é `suspend`, o Retrofit trata da thread de rede e o
`viewModelScope` cancela o pedido automaticamente quando o ViewModel é destruído.

```kotlin
interface OverpassApi {
    @FormUrlEncoded
    @POST("api/interpreter")
    suspend fun procurar(@Field("data") query: String): OverpassResponse
}

class MapViewModel(private val repo: EcopontoRepository) : ViewModel() {
    private val _ecopontos = MutableStateFlow<List<Ecoponto>>(emptyList())
    val ecopontos: StateFlow<List<Ecoponto>> = _ecopontos.asStateFlow()
    val aCarregar = MutableStateFlow(false)
    val mensagem = MutableStateFlow<String?>(null)

    fun carregar(lat: Double, lon: Double) {
        viewModelScope.launch {                        // cancelado em onCleared()
            aCarregar.value = true
            try {
                _ecopontos.value = repo.atualizar(lat, lon)   // função suspend
            } catch (e: IOException) {
                mensagem.value = "Sem ligação"
            } finally {
                aCarregar.value = false
            }
        }
    }
}
```

## Diferenças a destacar na apresentação

| | Java | Kotlin |
|---|---|---|
| Execução assíncrona | `ExecutorService` ou `Call.enqueue()` | coroutines (`suspend`, `viewModelScope`) |
| Estado observável | `LiveData` | `StateFlow` / `Flow` |
| Cancelamento | manual (`shutdownNow()`, `Call.cancel()`) | automático com o scope |
| Voltar à thread principal | `postValue` / `Handler` | `Dispatchers.Main` (por omissão no `viewModelScope`) |
| Room | DAO síncrono chamado no executor | DAO com funções `suspend` ou `Flow` |
