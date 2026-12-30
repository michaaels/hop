# De tu conector a Hop 2.21, herramienta por herramienta

Hop 2.21 ya trae su propio servidor MCP, `hop mcp serve`. Por eso tu conector no se copia tal cual: cada cosa que hace se añade a ese servidor, con sus nombres y sus reglas. Estas son las 50 herramientas del conector y con qué se hace lo mismo.

«En Hop» es que ya estaba o ya está fusionado. Los números son las entregas de [`resumen.md`](resumen.md).

| Tu conector | Hop 2.21 | Dónde está |
|---|---|---|
| **Ver el proyecto** | | |
| `hop_config`, `hop_capabilities` | Las instrucciones que el servidor da al conectar | En Hop |
| `hop_list_definitions`, `hop_catalog` | `list_nodes` | En Hop |
| `hop_inspect`, `hop_dependencies`, `hop_component_lineage` | `get_node` | En Hop |
| `hop_context` | `get_node`, y `get_file` para el flujo entero | En Hop, y la 18 |
| `hop_component` | `get_transform`, `get_action` | En Hop |
| `hop_search`, `hop_read_text` | `search_files`, `get_file` | 18 |
| `hop_find_table`, `hop_impact_analysis` | `search_nodes` y `get_node`, con las tablas en el índice | [#10325](https://github.com/apache/hop/pull/10325) |
| `hop_definition_diff` | `compare_files` | [#10329](https://github.com/apache/hop/pull/10329) |
| `hop_environment_diff` | `compare_environments` | 13 |
| `hop_plugins`, `hop_component_types`, `hop_metadata_types` | `list_nodes` | En Hop |
| `hop_validate` | `validate_file` | En Hop |
| **Conexiones, servidores y auditorías** | | |
| `hop_metadata_list`, `hop_metadata_dependencies` | `list_nodes`, `get_node` | En Hop |
| `hop_metadata_get` | `get_metadata_object` | [#10276](https://github.com/apache/hop/pull/10276) |
| `hop_metadata_schema` | `get_metadata_schema` | En Hop |
| `hop_mutate_metadata` | `propose_metadata_object` para crear, `propose_metadata_change` para cambiar | En Hop, y [#10276](https://github.com/apache/hop/pull/10276) |
| `hop_resolve_configuration` | `get_metadata_object` da la configuración, sin calcular el valor de cada variable | [#10276](https://github.com/apache/hop/pull/10276) |
| `hop_test_connection` | `test_connection` | 4 |
| `hop_schema_compare` | `list_tables`, `get_table` | 17 |
| **Crear y cambiar flujos** | | |
| `hop_component_schema` | `get_component_schema`, y `get_documentation` para leer el manual | En Hop, [#10320](https://github.com/apache/hop/pull/10320) y [#10318](https://github.com/apache/hop/pull/10318) |
| `hop_prepare_correction_plan`, `hop_mutate_definition` | `propose_pipeline_change`, `propose_workflow_change` | En Hop; parámetros y errores en la 8, ordenar el dibujo en [#10337](https://github.com/apache/hop/pull/10337) |
| `hop_correction_plan_status` | `get_proposal`, `list_proposals` | En Hop |
| `hop_apply_correction_plan` | `apply_proposal`, `reject_proposal` | En Hop |
| `hop_rollback_mutation` | `undo_proposal` | [#10327](https://github.com/apache/hop/pull/10327) |
| **Ejecutar** | | |
| `hop_execute`, `hop_start_execution`, `hop_stop_execution` | `start_execution`, `stop_execution` | 2 y 3 |
| `hop_test_definition`, `hop_deep_check` | `verify_file` | 4 |
| `hop_execution_history` | `list_executions` | [#10274](https://github.com/apache/hop/pull/10274) |
| `hop_execution_status`, `hop_execution_detail`, `hop_execution_children`, `hop_execution_metrics` | `get_execution` | [#10274](https://github.com/apache/hop/pull/10274) |
| `hop_execution_log`, `hop_logs` | `get_execution_log` | [#10274](https://github.com/apache/hop/pull/10274) |
| `hop_diagnose_execution` | `get_execution` dice qué paso falló y de qué tipo es el fallo; el detalle, en `get_execution_log` | [#10274](https://github.com/apache/hop/pull/10274) |
| `hop_data_profile` | `get_execution_rows` | 14 |
| **Trabajar a la vez que una persona** | | |
| Live Sync en Hop y en Hop Web: ver lo que cambia el agente | El lienzo marca lo nuevo y lo cambiado | 19 |
| `hop_live_ui_status`, conectar un agente a tu ventana | Sin programar | Propuesta [#10335](https://github.com/apache/hop/issues/10335) |

## Lo que no pasa

- **`hop_runtime_metrics`** mide el índice propio de tu conector, que en Hop es otro.
- **`hop_web_request`** lee las páginas de estado de un Hop Server. En la 2.21 eso lo dan `test_connection` y `get_execution`.

## Lo que tu conector no hace

- Crear proyectos y entornos, e instalar plugins: [#10322](https://github.com/apache/hop/pull/10322).
- Crear y cambiar cualquier tipo de conexión, como REST o correo.
- Leer el manual de Hop: [#10318](https://github.com/apache/hop/pull/10318).
- Que Hop pregunte antes de pisar un archivo que cambió el agente: [#10334](https://github.com/apache/hop/pull/10334).
