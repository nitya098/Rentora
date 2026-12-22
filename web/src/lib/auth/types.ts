export type User = {
  id: string;
  email: string;
  displayName: string | null;
  createdAt: string;
  /** Can open the admin panel. */
  admin?: boolean;
};

export type Session = {
  accessToken: string;
  tokenType: "Bearer";
  expiresInSeconds: number;
  isNewUser: boolean;
  user: User;
};
