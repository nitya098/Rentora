package com.rentora.tenancy.invite;

import com.rentora.tenancy.TenancyRole;

/** Delivers invite links by email. An interface so tests can capture the link instead of sending it. */
public interface InviteMailer {

    void sendInvite(String email, String inviterName, String propertyNickname, TenancyRole role, String link);
}
