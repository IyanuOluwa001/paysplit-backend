package com.paysplit.user.entity;

/** Simulated identity verification. Only an ADMIN can change it; income is accepted only for VERIFIED users. */
public enum VerificationStatus { PENDING, VERIFIED, REJECTED }
