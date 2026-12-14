type ClassNameStyle = { className?: string };

export type LogoStyles = Partial<Record<"className" | `className${2 | 3 | 4}`, string>>;
export type MediaTile2Styles = Partial<Record<"className" | `className${2 | 3 | 4 | 5 | 6 | 7 | 8}`, string>>;
export type MediaTile3Styles = ClassNameStyle;
export type TextLinkStyles = ClassNameStyle & { className2?: string };
export type TileStyles = ClassNameStyle;
export type Tile2Styles = ClassNameStyle;
export type Tile3Styles = ClassNameStyle;
