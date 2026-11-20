# Modelos lidos por reflexão (Gson) a partir das respostas JSON das APIs.
-keep class pt.ubi.ecoponto.data.remote.** { *; }
-keep class pt.ubi.ecoponto.data.model.** { *; }

# Linhas e ficheiros nos erros, para os relatórios de falhas serem legíveis.
-keepattributes SourceFile,LineNumberTable,Signature,*Annotation*
