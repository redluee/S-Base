import type { ComponentType } from "react";
import type { ListItem, SList } from "@backend/types/lists";

export interface CardFeatures {
  image: boolean;
  link: boolean;
  notes: boolean;
}

export interface CardExtraProps {
  item: ListItem;
  list: SList;
  color: string;
}

export interface CardSpec {
  features: CardFeatures;
  Before?: ComponentType<CardExtraProps>;
  After?: ComponentType<CardExtraProps>;
}
