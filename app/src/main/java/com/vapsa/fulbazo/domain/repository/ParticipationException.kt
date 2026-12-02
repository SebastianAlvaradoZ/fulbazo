package com.vapsa.fulbazo.domain.repository

class MatchFullException : IllegalStateException("El partido está lleno")
class MatchClosedException : IllegalStateException("El partido ya no admite jugadores")
class ParticipationPermissionException : IllegalStateException("Operación no autorizada")
