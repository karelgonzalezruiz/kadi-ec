# Motor de KADI: los jobs de Spark ya compilados, la ingesta en Python y el programa que los encadena.
# Se construye desde la raíz del repositorio (docker compose build motor); no hace falta Java ni Python en la PC.
ARG SPARK_VERSION=3.5.10-java17-python3

FROM eclipse-temurin:17-jdk AS compilacion
WORKDIR /src
COPY kadi-core ./
RUN chmod +x gradlew && ./gradlew --no-daemon jar conectorKafka -q --console=plain \
 && mkdir /jobs && cp kadi-*/build/libs/kadi-*.jar /jobs/

FROM apache/spark:${SPARK_VERSION}
USER root
WORKDIR /opt/kadi
COPY ingestion/requirements.txt /tmp/req/ingesta.txt
COPY infra/motor/requirements.txt /tmp/req/motor.txt
# La imagen de Spark trae Python 3.10 y la ingesta pide uno más nuevo
ENV UV_PYTHON_INSTALL_DIR=/opt/python
RUN pip install --no-cache-dir -q uv && uv venv -q --python 3.12 /opt/kadi/venv \
 && uv pip install -q --no-cache --python /opt/kadi/venv -r /tmp/req/ingesta.txt -r /tmp/req/motor.txt
COPY infra/spark/log4j2.properties infra/spark/core-site.xml /opt/spark/conf/
COPY --from=compilacion /jobs jobs
COPY --from=compilacion /src/kadi-streaming/build/conector conector
COPY ingestion ingestion
COPY infra/motor/motor.py motor.py
ENV PYTHONUTF8=1 PYTHONUNBUFFERED=1
ENTRYPOINT ["/opt/kadi/venv/bin/python", "/opt/kadi/motor.py"]
