/**
 * Offline Rule-Based AI Interior & Furniture Design Assistant.
 * Runs locally without external APIs or credentials.
 */
export function generateDesignRecommendations({ objects, roomConfig }) {
  const tips = [];
  const types = new Set(objects.map((o) => o.objectType));
  const area = (roomConfig.width || 6) * (roomConfig.length || 5);

  if (objects.length === 0) {
    tips.push({
      title: 'Start with an Anchor Furniture Piece',
      detail: `Your ${roomConfig.width}m × ${roomConfig.length}m space (${area.toFixed(1)} m²) is empty. Try placing a Study Table or Lounge Sofa in the center, or load a Room Template.`,
      suggestType: 'SOFA'
    });
    return tips;
  }

  if (types.has('BED') && !types.has('WARDROBE')) {
    tips.push({
      title: 'Add Bedroom Storage',
      detail: 'A Bed is placed without storage. Placing a Walnut Wardrobe along the back wall improves room balance.',
      suggestType: 'WARDROBE'
    });
  }
  if (types.has('TABLE') && !types.has('CHAIR')) {
    tips.push({
      title: 'Pair Table with Seating',
      detail: 'Add a Modern Chair facing your Table (-0.6m Z offset) to complete the functional workstation.',
      suggestType: 'CHAIR'
    });
  }
  if (types.has('SOFA') && !types.has('RUG')) {
    tips.push({
      title: 'Ground Seating with an Area Rug',
      detail: 'Adding an Area Rug beneath the Sofa zone defines the living area visually.',
      suggestType: 'RUG'
    });
  }
  if (!types.has('PLANT') && !types.has('LAMP')) {
    tips.push({
      title: 'Enhance Warmth & Lighting',
      detail: 'Add a Potted Plant or Floor Lamp in a corner to soften hard architectural lines.',
      suggestType: 'PLANT'
    });
  }
  if (tips.length === 0) {
    tips.push({
      title: 'Balanced Spatial Layout',
      detail: `Good proportion: ${objects.length} object(s) arranged in ${area.toFixed(1)} m². Try switching material presets (Oak / Walnut / Brushed Metal) or capturing a Version Snapshot.`,
      suggestType: null
    });
  }
  return tips;
}
