import React, { createContext, useContext, useState, useEffect, useCallback } from 'react';
import type { UserRole, Facility } from '../types';
import { authApi } from '../api/authApi';
import { facilityApi } from '../api/facilityApi';

export interface UserSession {
  userId: string;
  username: string;
  role: UserRole;
  facilityId: string;
}

interface AuthContextType {
  token: string | null;
  user: UserSession | null;
  facility: Facility | null;
  isAuthenticated: boolean;
  isLoading: boolean;
  login: (token: string, userId: string, role: UserRole, facilityId: string, username: string) => Promise<void>;
  logout: () => void;
  refreshFacility: () => Promise<void>;
}

const AuthContext = createContext<AuthContextType | undefined>(undefined);

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [token, setToken] = useState<string | null>(() => localStorage.getItem('parkassist_jwt'));
  const [user, setUser] = useState<UserSession | null>(() => {
    const saved = localStorage.getItem('parkassist_user');
    return saved ? JSON.parse(saved) : null;
  });
  const [facility, setFacility] = useState<Facility | null>(null);
  const [isLoading, setIsLoading] = useState<boolean>(true);

  const fetchFacilityData = useCallback(async () => {
    try {
      const fac = await facilityApi.getMyFacility();
      setFacility(fac);
    } catch (err) {
      console.error('Failed to load current facility info', err);
    }
  }, []);

  useEffect(() => {
    const initAuth = async () => {
      const savedToken = localStorage.getItem('parkassist_jwt');
      if (savedToken) {
        try {
          const authUser = await authApi.getCurrentUser();
          const currentUser = user || {
            userId: authUser.userId,
            role: authUser.role,
            facilityId: authUser.facilityId,
            username: 'User',
          };
          setUser(currentUser);
          localStorage.setItem('parkassist_user', JSON.stringify(currentUser));
          await fetchFacilityData();
        } catch {
          localStorage.removeItem('parkassist_jwt');
          localStorage.removeItem('parkassist_user');
          setToken(null);
          setUser(null);
        }
      }
      setIsLoading(false);
    };

    initAuth();
  }, [fetchFacilityData]);

  const login = async (
    newToken: string,
    userId: string,
    role: UserRole,
    facilityId: string,
    username: string
  ) => {
    localStorage.setItem('parkassist_jwt', newToken);
    const session: UserSession = { userId, username, role, facilityId };
    localStorage.setItem('parkassist_user', JSON.stringify(session));
    setToken(newToken);
    setUser(session);
    await fetchFacilityData();
  };

  const logout = () => {
    localStorage.removeItem('parkassist_jwt');
    localStorage.removeItem('parkassist_user');
    setToken(null);
    setUser(null);
    setFacility(null);
  };

  const refreshFacility = async () => {
    if (token) {
      await fetchFacilityData();
    }
  };

  return (
    <AuthContext.Provider
      value={{
        token,
        user,
        facility,
        isAuthenticated: !!token && !!user,
        isLoading,
        login,
        logout,
        refreshFacility,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
};

export const useAuth = (): AuthContextType => {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
};
