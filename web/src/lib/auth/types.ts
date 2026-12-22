export type User = {
  id: string;
  email: string;
  displayName: string | null;
  createdAt: string;
  /** Can open the admin panel. */
  admin?: boolean;
  /** Accepted the terms and privacy notice currently in force. */
  termsAccepted: boolean;
  termsVersion: string | null;
  termsAcceptedAt: string | null;
  currentTermsVersion: string;
};

export type Session = {
  accessToken: string;
  tokenType: "Bearer";
  expiresInSeconds: number;
  isNewUser: boolean;
  user: User;
};
