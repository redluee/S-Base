import { t } from "elysia";

export const literals = <T extends string | number>(values: readonly T[]) => t.Union(values.map((v) => t.Literal(v)));

export const wholeNumber = (minimum: number, maximum: number) => t.Numeric({ minimum, maximum, multipleOf: 1 });
