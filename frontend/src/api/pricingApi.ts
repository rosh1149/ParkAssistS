import { apiClient } from './client';
import type { PricingRule, CreatePricingRuleRequest } from '../types';

export const pricingApi = {
  listRules: async (): Promise<PricingRule[]> => {
    const res = await apiClient.get<PricingRule[]>('/pricing-rules');
    return res.data;
  },

  createRule: async (data: CreatePricingRuleRequest): Promise<PricingRule> => {
    const res = await apiClient.post<PricingRule>('/pricing-rules', data);
    return res.data;
  },

  updateRule: async (ruleId: string, data: CreatePricingRuleRequest): Promise<PricingRule> => {
    const res = await apiClient.put<PricingRule>(`/pricing-rules/${ruleId}`, data);
    return res.data;
  },
};
