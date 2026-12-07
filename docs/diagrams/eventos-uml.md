# Diagrama UML (Classes) — Eventos e Inscrições

> Complementa o [Diagrama ER](./eventos-er.md) (nível de tabela) com a visão das **classes de domínio
> Java/JPA** implementadas em `src/main/java/com/chama/backend/modules/`, seguindo o mesmo estilo
> de [`User.java`](../../src/main/java/com/chama/backend/modules/user/model/User.java) (campos
> privados, `UUID` gerado em `@PrePersist`, enums `@Enumerated(EnumType.STRING)`). Modelo de dados e
> decisões de negócio completos: [Spec 06](../specs/06-modelo-dados-eventos.md).

```mermaid
classDiagram
    class User {
        -UUID id
        -String email
        -UserRole role
    }

    class Event {
        -UUID id
        -String title
        -String description
        -String city
        -String stateUf
        -String address
        -String onlineUrl
        -String coverImageUrl
        -Instant startsAt
        -Instant endsAt
        -Instant registrationClosesAt
        -Integer capacity
        -Instant createdAt
        -Instant updatedAt
        -Instant deletedAt
    }

    class EventRegistration {
        -UUID id
        -Instant registeredAt
        -Instant cancelledAt
        -Instant createdAt
        -Instant updatedAt
    }

    class EventCategory {
        <<enumeration>>
        IDEATHON
        WORKSHOP
        PALESTRA
        HACKATHON
        MENTORIA
        VISITA_TECNICA
        FEIRA
        OUTRO
    }

    class EventModality {
        <<enumeration>>
        PRESENCIAL
        ONLINE
        HIBRIDO
    }

    class EventStatus {
        <<enumeration>>
        DRAFT
        PUBLISHED
        CANCELLED
        COMPLETED
    }

    class RegistrationStatus {
        <<enumeration>>
        CONFIRMED
        CANCELLED
    }

    Event "0..*" --> "1" User : organizer
    EventRegistration "0..*" --> "1" User : user
    EventRegistration "0..*" --> "1" Event : event
    Event --> EventCategory : category
    Event --> EventModality : modality
    Event --> EventStatus : status
    EventRegistration --> RegistrationStatus : status
```

## Notas de leitura

- `city`/`stateUf` são atributos simples de texto em `Event` (sem classes `State`/`City` próprias) —
  mesma decisão de não normalizar explicada na [Spec 06](../specs/06-modelo-dados-eventos.md#5-por-que-não-normalizar-em-statescities-trade-off).
- `User` não é redesenhado por completo aqui — é a mesma entidade da
  [Spec 03](../specs/03-modelo-dados.md); só os campos relevantes para o domínio de eventos aparecem.
- Getters/setters e os construtores (`protected` sem args para o Hibernate + construtor público com os
  campos obrigatórios) foram omitidos do diagrama para focar em atributos e relacionamentos — seguem o
  mesmo padrão de `User.java`.
